// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import dev.photocleaner.domain.write.MediaWrite
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.confirm
import dev.photocleaner.testing.photos
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteRepositoryTest {

    private val source = FakeMediaSource(photos(1, 2, 3, 4))
    private val repository = FavoriteRepositoryImpl(source)
    private val items = source.items

    private fun write() = repository.writes.progress.value.write
    private fun batch() = repository.writes.progress.value.current?.map { it.id }

    @Test
    fun `the favourites are what the system says, read again on request`() = runBlocking {
        source.favorites = setOf(2L, 4L)
        assertTrue(repository.favorites.value.isEmpty()) // nothing read yet

        repository.refresh()

        assertEquals(setOf(2L, 4L), repository.favorites.value)
    }

    @Test
    fun `marking starts a write for what is not a favourite yet and leaves the rest alone`() = runBlocking {
        source.favorites = setOf(2L)
        repository.refresh()

        repository.set(items.filter { it.id in setOf(1L, 2L, 3L) }, favorite = true)

        assertEquals(MediaWrite.Favorite(true), write())
        assertEquals(listOf(1L, 3L), batch())
    }

    @Test
    fun `unmarking starts a write for what is a favourite`() = runBlocking {
        source.favorites = setOf(2L, 3L)
        repository.refresh()

        repository.set(items.filter { it.id in setOf(1L, 2L) }, favorite = false)

        assertEquals(MediaWrite.Favorite(false), write())
        assertEquals(listOf(2L), batch())
    }

    @Test
    fun `nothing to change, no request`() = runBlocking {
        source.favorites = setOf(1L)
        repository.refresh()

        repository.set(items.take(1), favorite = true)

        assertNull(write())
    }

    @Test
    fun `a favourite shows only once the system confirms it`() = runBlocking {
        repository.set(items.take(2), favorite = true)
        assertTrue(repository.favorites.value.isEmpty()) // the dialog is still open

        repository.confirm(source, 1, 2)

        assertEquals(setOf(1L, 2L), repository.favorites.value)
        assertNull(write()) // finished
    }

    @Test
    fun `an answer of no changes nothing`() = runBlocking {
        repository.set(items.take(2), favorite = true)

        repository.writes.resolve(allowed = false)

        assertTrue(repository.favorites.value.isEmpty())
        assertNull(write())
    }

    @Test
    fun `only what the system really marked counts, even when it says yes`() = runBlocking {
        repository.set(items.take(3), favorite = true)

        repository.confirm(source, 1, 3) // photo 2 was not marked

        assertEquals(setOf(1L, 3L), repository.favorites.value)
    }

    @Test
    fun `a second request while one is open is ignored`() = runBlocking {
        repository.set(items.take(1), favorite = true)

        repository.set(items.drop(1).take(1), favorite = true)

        assertEquals(listOf(1L), batch())
    }

    @Test
    fun `a request that could not be shown leaves a clean start`() = runBlocking {
        repository.set(items.take(1), favorite = true)

        repository.writes.reset()

        assertNull(write())
        repository.set(items.take(1), favorite = true)
        assertEquals(listOf(1L), batch())
    }

    @Test
    fun `a favourite written by another app shows after a refresh`() = runBlocking {
        repository.refresh()
        source.favorites = setOf(3L)

        repository.refresh()

        assertEquals(setOf(3L), repository.favorites.value)
    }
}
