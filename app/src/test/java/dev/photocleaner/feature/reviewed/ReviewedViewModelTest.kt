// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.reviewed

import dev.photocleaner.data.MediaRepositoryImpl
import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.photo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewedViewModelTest {

    private val dao = FakeDecisionDao()
    private val source = FakeMediaSource((6L downTo 1L).map { photo(it, "DCIM/Camera/") }) // newest first, as the gallery returns it

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        decided(1, Decision.KEEP)
        decided(2, Decision.KEEP)
        decided(3, Decision.KEEP)
        decided(4, Decision.TRASH)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = ReviewedViewModel(
        MediaRepositoryImpl(source, dao, clock = { 50L }, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined),
    ).also { it.load() }

    private fun decided(id: Long, decision: Decision) = runBlocking {
        dao.upsert(DecisionEntity(id, decision, sizeBytes = 0, dateTakenMillis = 0, bucketName = null, decidedAt = 1))
    }

    private fun ReviewedViewModel.ids() = state.value.items.map { it.id }

    @Test
    fun `starts loading`() {
        val vm = ReviewedViewModel(MediaRepositoryImpl(source, dao, clock = { 50L }, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined))

        assertTrue(vm.state.value.loading)
    }

    @Test
    fun `lists only the kept items, newest first`() {
        assertEquals(listOf(3L, 2L, 1L), viewModel().ids())
    }

    @Test
    fun `ticking and select all work as in the trash`() {
        val vm = viewModel()

        vm.toggle(2)
        assertEquals(setOf(2L), vm.state.value.selected)

        vm.selectAll()
        assertEquals(setOf(1L, 2L, 3L), vm.state.value.selected)

        vm.clearSelection()
        assertTrue(vm.state.value.selected.isEmpty())
    }

    @Test
    fun `restore sends the ticked items back to the review and forgets their decision`() {
        val vm = viewModel()
        vm.toggle(1)
        vm.toggle(3)

        vm.restore()

        assertEquals(listOf(2L), vm.ids())
        assertNull(dao.rows[1L])
        assertNull(dao.rows[3L])
        assertEquals(Decision.KEEP, dao.rows[2L]?.decision)
        assertEquals(ReviewedMessage.Restored(2), vm.state.value.message)
        assertTrue(vm.state.value.selected.isEmpty())
    }

    @Test
    fun `delete sends the ticked items to the trash`() {
        val vm = viewModel()
        vm.toggle(2)

        vm.trash()

        assertEquals(listOf(3L, 1L), vm.ids())
        assertEquals(Decision.TRASH, dao.rows[2L]?.decision)
        assertEquals(Decision.KEEP, dao.rows[1L]?.decision)
        assertEquals(ReviewedMessage.Trashed(1), vm.state.value.message)
    }

    @Test
    fun `with nothing ticked the buttons act on every item`() {
        val vm = viewModel()

        vm.trash()

        assertTrue(vm.ids().isEmpty())
        assertEquals(Decision.TRASH, dao.rows[1L]?.decision)
        assertEquals(Decision.TRASH, dao.rows[2L]?.decision)
        assertEquals(Decision.TRASH, dao.rows[3L]?.decision)
        assertEquals(ReviewedMessage.Trashed(3), vm.state.value.message)
    }

    @Test
    fun `undo after a delete keeps the items again`() {
        val vm = viewModel()
        vm.toggle(2)
        vm.trash()

        vm.undoLast()

        assertEquals(Decision.KEEP, dao.rows[2L]?.decision)
        assertEquals(listOf(3L, 2L, 1L), vm.ids())
        assertNull(vm.state.value.message)
    }

    @Test
    fun `undo after a restore keeps the items again`() {
        val vm = viewModel()
        vm.restore()
        assertTrue(vm.ids().isEmpty())

        vm.undoLast()

        assertEquals(listOf(3L, 2L, 1L), vm.ids())
        assertEquals(Decision.KEEP, dao.rows[1L]?.decision)
    }

    @Test
    fun `reloading picks up what was kept in the meantime`() {
        val vm = viewModel()
        decided(5, Decision.KEEP)

        vm.load()

        assertEquals(listOf(5L, 3L, 2L, 1L), vm.ids())
    }

    @Test
    fun `an item that leaves the list cannot stay ticked`() {
        val vm = viewModel()
        vm.toggle(1)

        decided(1, Decision.TRASH)

        assertTrue(vm.state.value.selected.isEmpty())
    }

    @Test
    fun `nothing to act on means nothing happens`() {
        val vm = viewModel()
        vm.restore()
        vm.messageShown()

        vm.trash()

        assertNull(vm.state.value.message)
    }
}
