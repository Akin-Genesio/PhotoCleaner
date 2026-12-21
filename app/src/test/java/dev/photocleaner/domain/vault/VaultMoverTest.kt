// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.vault

import dev.photocleaner.data.VaultFileStore
import dev.photocleaner.data.VaultRepositoryImpl
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.FakeVaultDao
import dev.photocleaner.testing.photo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VaultMoverTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val items = listOf(1L, 2L, 3L).map { photo(it, "DCIM/Camera/").copy(displayName = "IMG_$it.jpg") }
    private val source = FakeMediaSource(items).also { s -> items.forEach { s.bytes[it.id] = "p${it.id}".toByteArray() } }
    private var counter = 0
    private val vault by lazy {
        VaultRepositoryImpl(FakeVaultDao(), VaultFileStore(folder.newFolder("vault")), source, FakeDecisionDao(), clock = { 1L }, newUuid = { "u${++counter}" })
    }
    private val mover by lazy { VaultMover(vault) }

    @Test
    fun `finishing counts what the move added, the copies whose originals are gone`() = runBlocking {
        assertEquals(2, mover.moveIn(items.take(2)))
        source.items = items.drop(2) // the deletion of the two originals went through

        assertEquals(2, mover.finish())
    }

    @Test
    fun `a refused deletion adds nothing and leaves no copy`() = runBlocking {
        mover.moveIn(items.take(2)) // the originals stay: the user said no

        assertEquals(0, mover.finish())
        assertEquals(0, folder.root.resolve("vault").list()!!.size)
    }

    @Test
    fun `a partly done deletion counts only the originals that went`() = runBlocking {
        mover.moveIn(items)
        source.items = items.filter { it.id == 2L } // photos 1 and 3 were deleted, photo 2 is still there

        assertEquals(2, mover.finish())
    }

    @Test
    fun `the count is of this move, not of what the vault already held`() = runBlocking {
        mover.moveIn(items.take(1))
        source.items = items.drop(1)
        mover.finish()

        mover.moveIn(items.drop(1).take(1))
        source.items = items.drop(2)

        assertEquals(1, mover.finish())
    }
}
