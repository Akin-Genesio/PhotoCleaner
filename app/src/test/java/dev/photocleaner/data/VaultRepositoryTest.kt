// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaType
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.FakeVaultDao
import dev.photocleaner.testing.photo
import dev.photocleaner.testing.video
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class VaultRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val whatsapp = photo(1, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/").copy(displayName = "IMG-1.jpg")
    private val camera = photo(2, "DCIM/Camera/").copy(displayName = "PXL_2.jpg")
    private val clip = video(3, "DCIM/Camera/").copy(displayName = "VID_3.mp4")
    private val source = FakeMediaSource(listOf(whatsapp, camera, clip)).also {
        it.bytes[1] = "one".toByteArray()
        it.bytes[2] = "two".toByteArray()
        it.bytes[3] = "three-video".toByteArray()
    }
    private val dao = FakeVaultDao()
    private val decisions = FakeDecisionDao()
    private var counter = 0
    private lateinit var files: VaultFileStore
    private lateinit var vault: VaultRepositoryImpl

    private fun build() {
        files = VaultFileStore(folder.newFolder("vault"))
        vault = VaultRepositoryImpl(dao, files, source, decisions, clock = { 500L }, newUuid = { "u${++counter}" })
    }

    private fun vaultFiles(): List<String> = File(folder.root, "vault").list()!!.sorted()

    @Test
    fun `copying keeps the bytes and lists nothing until the originals are gone`() = runBlocking {
        build()

        val copied = vault.copyIn(listOf(whatsapp, clip))

        assertEquals(listOf(1L, 3L), copied.map { it.id })
        assertEquals(listOf("u1", "u2"), vaultFiles())
        assertEquals("three-video", File(folder.root, "vault/u2").readText())
        assertEquals(emptyList<Any>(), vault.items.first()) // still waiting
        assertEquals(listOf(false, false), dao.rows.values.map { it.committed })
    }

    @Test
    fun `an item that cannot be opened is left out`() = runBlocking {
        build()
        source.bytes.remove(2)

        val copied = vault.copyIn(listOf(camera, whatsapp))

        assertEquals(listOf(1L), copied.map { it.id })
    }

    @Test
    fun `settling keeps the copies whose originals are gone and forgets their decisions`() = runBlocking {
        build()
        decisions.upsert(DecisionEntity(1, Decision.KEEP, 3, 1, null, 1, MediaType.IMAGE))
        vault.copyIn(listOf(whatsapp))
        source.items = listOf(camera, clip) // the original was deleted

        val gone = vault.settle(listOf(1L))

        assertEquals(setOf(1L), gone)
        assertEquals(listOf("IMG-1.jpg"), vault.items.first().map { it.name })
        assertFalse(decisions.rows.containsKey(1L))
    }

    @Test
    fun `a copy whose original is still there is thrown away`() = runBlocking {
        build()
        vault.copyIn(listOf(camera))

        val gone = vault.settle(listOf(2L)) // the user said no to the deletion

        assertEquals(emptySet<Long>(), gone)
        assertEquals(emptyList<String>(), vaultFiles())
        assertTrue(dao.rows.isEmpty())
    }

    @Test
    fun `recovering settles every unfinished copy, after a stop in the middle of a move`() = runBlocking {
        build()
        vault.copyIn(listOf(whatsapp, camera))
        source.items = listOf(camera, clip) // only the first original got deleted

        vault.recover()

        assertEquals(listOf("IMG-1.jpg"), vault.items.first().map { it.name })
        assertEquals(listOf("u1"), vaultFiles())
    }

    @Test
    fun `restoring puts the file back in the gallery under its name and empties the vault of it`() = runBlocking {
        build()
        vault.copyIn(listOf(whatsapp))
        source.items = listOf(camera, clip)
        vault.settle(listOf(1L))

        val restored = vault.restore(listOf("u1"))

        assertEquals(1, restored)
        assertEquals("IMG-1.jpg", source.insertedNames.values.single())
        assertEquals("one", String(source.inserted.values.single()))
        assertEquals(emptyList<Any>(), vault.items.first())
        assertEquals(emptyList<String>(), vaultFiles())
    }

    @Test
    fun `a restore the system refuses keeps the item in the vault`() = runBlocking {
        build()
        vault.copyIn(listOf(whatsapp))
        source.items = listOf(camera, clip)
        vault.settle(listOf(1L))
        source.insertFails = true

        assertEquals(0, vault.restore(listOf("u1")))
        assertEquals(1, vault.items.first().size)
        assertEquals(listOf("u1"), vaultFiles())
    }

    @Test
    fun `deleting for good removes the file and the row`() = runBlocking {
        build()
        vault.copyIn(listOf(whatsapp))
        source.items = listOf(camera, clip)
        vault.settle(listOf(1L))

        vault.deleteForever(listOf("u1"))

        assertEquals(emptyList<Any>(), vault.items.first())
        assertEquals(emptyList<String>(), vaultFiles())
    }

    @Test
    fun `a restored file goes back to its camera folder, but one from another app's private folder goes to the vault folder`() = runBlocking {
        build()
        vault.copyIn(listOf(whatsapp, camera))
        source.items = listOf(clip)
        vault.settle(listOf(1L, 2L))

        vault.restore(listOf("u1", "u2"))

        assertEquals(
            listOf("Pictures/PhotoCleaner Cofre/", "DCIM/Camera/"),
            source.insertedFolders.values.toList(),
        )
    }
}
