// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import dev.photocleaner.testing.photo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class AlbumsTest {

    // Newest first. 3 is from WhatsApp, 2 from the camera.
    private val items = listOf(
        photo(5, "Download/"),
        photo(4, "DCIM/Camera/"),
        photo(3, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/"),
        photo(2, "DCIM/Camera/"),
        photo(1, "DCIM/Camera/"),
    )

    @Test
    fun `an album counts its items that are still shown, and the ones still to review`() {
        val records = listOf(AlbumRecord("Viagem", coverId = null, members = setOf(1L, 2L, 3L, 99L)))

        val album = albumsOf(items, decisions = mapOf(2L to Decision.KEEP), records = records).single()

        assertEquals(3, album.total) // 99 is no longer in the gallery
        assertEquals(2, album.pending)
    }

    @Test
    fun `what is in the trash does not count`() {
        val records = listOf(AlbumRecord("Viagem", null, setOf(1L, 2L)))

        val album = albumsOf(items, mapOf(1L to Decision.TRASH), records).single()

        assertEquals(1, album.total)
    }

    @Test
    fun `the albums come sorted by name, and an empty one stays with no cover`() {
        val records = listOf(AlbumRecord("viagem", null, setOf(1L)), AlbumRecord("Festa", null, emptySet()))

        val albums = albumsOf(items, emptyMap(), records)

        assertEquals(listOf("Festa", "viagem"), albums.map { it.name })
        assertNull(albums[0].cover)
        assertEquals(0, albums[0].total)
    }

    @Test
    fun `the cover is the one the user picked, otherwise the newest item`() {
        val members = setOf(1L, 2L, 3L)

        assertEquals(3L, albumsOf(items, emptyMap(), listOf(AlbumRecord("A", null, members))).single().cover?.id)
        assertEquals(1L, albumsOf(items, emptyMap(), listOf(AlbumRecord("A", 1L, members))).single().cover?.id)
    }

    @Test
    fun `a cover that left the album or went to the trash falls back to the newest`() {
        val record = AlbumRecord("A", coverId = 1L, members = setOf(1L, 2L, 3L))

        assertEquals(3L, albumsOf(items, mapOf(1L to Decision.TRASH), listOf(record)).single().cover?.id)
        assertEquals(3L, albumsOf(items, emptyMap(), listOf(record.copy(coverId = 99L))).single().cover?.id)
    }

    @Test
    fun `an item in an album stays in its category, and the album filter reads the members`() {
        val whatsapp = items.first { it.id == 3L }
        val members = setOf(3L)

        assertTrue(MediaFilter.InCategory(Category.WhatsApp).matches(whatsapp, ZoneOffset.UTC))
        assertTrue(MediaFilter.InAlbum("Viagem").matches(whatsapp, ZoneOffset.UTC, albumMembers = members))
        assertEquals(false, MediaFilter.InAlbum("Viagem").matches(items.first { it.id == 4L }, ZoneOffset.UTC, albumMembers = members))
    }

    @Test
    fun `an item can be in several albums`() {
        val records = listOf(AlbumRecord("A", null, setOf(1L)), AlbumRecord("B", null, setOf(1L, 2L)))

        val albums = albumsOf(items, emptyMap(), records)

        assertEquals(listOf(1, 2), albums.map { it.total })
    }
}
