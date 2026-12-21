// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.vault

import dev.photocleaner.data.VaultFileStore
import dev.photocleaner.data.VaultRepositoryImpl
import dev.photocleaner.domain.repository.VaultSettings
import dev.photocleaner.domain.vault.VaultLock
import dev.photocleaner.domain.vault.VaultMover
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.FakeVaultDao
import dev.photocleaner.testing.photo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class VaultMoveViewModelTest {

    @get:Rule
    val folder = TemporaryFolder()

    private class Notice(override var noticeAccepted: Boolean = false) : VaultSettings

    private val items = listOf(1L, 2L, 3L, 4L, 5L).map { photo(it, "DCIM/Camera/").copy(displayName = "IMG_$it.jpg") }
    private val source = FakeMediaSource(items).also { s -> items.forEach { s.bytes[it.id] = "p${it.id}".toByteArray() } }
    private val lock = VaultLock()
    private val settings = Notice()
    private var screenLock = true
    private lateinit var vm: VaultMoveViewModel
    private lateinit var vault: VaultRepositoryImpl
    private var counter = 0

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        vault = VaultRepositoryImpl(
            FakeVaultDao(), VaultFileStore(folder.newFolder("vault")), source, FakeDecisionDao(), clock = { 1L }, newUuid = { "u${++counter}" },
        )
        vm = VaultMoveViewModel(VaultMover(vault), lock, settings) { screenLock }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** The copy runs on the IO dispatcher, so wait (briefly) for the deletion of the originals to be asked for. */
    private fun awaitDeletionRequest() = runBlocking {
        withTimeout(5_000) { while (!vm.writes.active) delay(10) }
    }

    @Test
    fun `the first gate names the items, up to three, and nothing is copied before it is confirmed`() {
        vm.request(items)

        val confirmation = vm.state.value.confirmation!!
        assertEquals(5, confirmation.count)
        assertEquals(listOf("IMG_1.jpg", "IMG_2.jpg", "IMG_3.jpg"), confirmation.names)
        assertFalse(vm.state.value.needsNotice)
        assertEquals(0, counter)
    }

    @Test
    fun `after the confirmation come the notice, then the phone's lock, then the move`() {
        vm.request(items.take(1))

        vm.confirm()
        assertTrue(vm.state.value.needsNotice)

        vm.acceptNotice()
        assertTrue(vm.state.value.needsAuth)
        assertEquals(0, counter)

        vm.authenticated()
        assertTrue(lock.unlocked.value)
        awaitDeletionRequest() // the copy was made and the originals' deletion is asked for
        assertEquals(1, counter)
    }

    @Test
    fun `an open vault and an accepted notice go straight from the confirmation to the move`() {
        settings.noticeAccepted = true
        lock.unlock()
        vm.request(items.take(2))

        vm.confirm()

        awaitDeletionRequest()
        assertEquals(2, counter)
    }

    @Test
    fun `backing out of any gate drops the request`() {
        vm.request(items)
        vm.cancel()
        assertNull(vm.state.value.confirmation)
        vm.confirm() // nothing pending any more
        assertEquals(0, counter)
        assertFalse(vm.state.value.needsNotice)
    }

    @Test
    fun `a phone without a screen lock cannot use the vault`() {
        screenLock = false

        vm.request(items)

        assertNull(vm.state.value.confirmation)
        assertEquals(VaultMoveMessage.NoScreenLock, vm.state.value.message)
    }
}
