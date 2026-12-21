// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import dev.photocleaner.domain.model.AlbumRecord
import dev.photocleaner.testing.FakeAlbumDao
import dev.photocleaner.testing.photo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumRepositoryTest {

    private val dao = FakeAlbumDao()
    private val repository = AlbumRepositoryImpl(dao)
    private val items = (1L..4L).map { photo(it, "DCIM/Camera/") }

    private fun items(vararg ids: Long) = items.filter { it.id in ids }
    private fun record(name: String) = repository.albums.value.first { it.name == name }

    @Test
    fun `adding to a name that does not exist makes the album, with the first photo as cover`() = runBlocking {
        repository.add("Viagem", items(2, 3))

        assertEquals(AlbumRecord("Viagem", coverId = 2L, members = setOf(2L, 3L)), record("Viagem"))
    }

    @Test
    fun `the cover of a new album can be chosen`() = runBlocking {
        repository.add("Viagem", items(2, 3), cover = 3)

        assertEquals(3L, record("Viagem").coverId)
    }

    @Test
    fun `a name that matches an album, ignoring case, joins it and leaves its cover`() = runBlocking {
        repository.add("Viagem", items(1))

        repository.add("viagem", items(2), cover = 2)

        assertEquals(1, repository.albums.value.size)
        assertEquals(AlbumRecord("Viagem", coverId = 1L, members = setOf(1L, 2L)), record("Viagem"))
    }

    @Test
    fun `adding the same item twice is harmless`() = runBlocking {
        repository.add("Viagem", items(1))
        repository.add("Viagem", items(1, 2))

        assertEquals(setOf(1L, 2L), record("Viagem").members)
    }

    @Test
    fun `an item can be in several albums`() = runBlocking {
        repository.add("Viagem", items(1))
        repository.add("Festa", items(1))

        assertEquals(setOf(1L), record("Viagem").members)
        assertEquals(setOf(1L), record("Festa").members)
    }

    @Test
    fun `taking items out leaves the rest and the album`() = runBlocking {
        repository.add("Viagem", items(1, 2, 3))

        repository.remove("viagem", items(1, 2))

        assertEquals(setOf(3L), record("Viagem").members)
    }

    @Test
    fun `an album emptied stays, to be filled again`() = runBlocking {
        repository.add("Viagem", items(1))

        repository.remove("Viagem", items(1))

        assertTrue(record("Viagem").members.isEmpty())
    }

    @Test
    fun `renaming keeps the items and the cover`() = runBlocking {
        repository.add("Viagem", items(1, 2), cover = 2)

        repository.rename("Viagem", "Férias")

        assertEquals(listOf("Férias"), repository.albums.value.map { it.name })
        assertEquals(AlbumRecord("Férias", coverId = 2L, members = setOf(1L, 2L)), record("Férias"))
        assertTrue(dao.members.none { it.albumKey == "viagem" })
    }

    @Test
    fun `renaming only the letter case keeps everything`() = runBlocking {
        repository.add("viagem", items(1))

        repository.rename("viagem", "Viagem")

        assertEquals(AlbumRecord("Viagem", coverId = 1L, members = setOf(1L)), record("Viagem"))
    }

    @Test
    fun `ending an album removes it and its list, and touches nothing else`() = runBlocking {
        repository.add("Viagem", items(1, 2))
        repository.add("Festa", items(1))

        repository.delete("Viagem")

        assertEquals(listOf("Festa"), repository.albums.value.map { it.name })
        assertEquals(setOf(1L), record("Festa").members)
    }

    @Test
    fun `a cover is chosen by name, ignoring case`() = runBlocking {
        repository.add("Viagem", items(1, 2))

        repository.setCover("VIAGEM", 2)

        assertEquals(2L, record("Viagem").coverId)
    }

    @Test
    fun `refresh reads what is stored`() = runBlocking {
        repository.add("Viagem", items(1))
        val other = AlbumRepositoryImpl(dao) // another screen's view of the same storage

        other.refresh()

        assertEquals(setOf(1L), other.albums.value.single().members)
    }

    @Test
    fun `nothing to add, nothing made`() = runBlocking {
        repository.add("Viagem", emptyList())

        assertTrue(repository.albums.value.isEmpty())
    }
}
