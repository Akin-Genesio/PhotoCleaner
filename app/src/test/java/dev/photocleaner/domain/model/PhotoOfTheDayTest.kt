// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import dev.photocleaner.testing.photo
import dev.photocleaner.testing.video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.random.Random

class PhotoOfTheDayTest {

    private val camera = photo(1, "DCIM/Camera/")
    private val whatsapp = photo(2, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/")
    private val screenshot = photo(3, "Pictures/Screenshots/")
    private val instagram = photo(4, "Pictures/Instagram/")
    private val clip = video(5, "DCIM/Camera/")
    private val items = listOf(camera, whatsapp, screenshot, instagram, clip)

    private fun pool(
        source: WidgetSource,
        decisions: Map<Long, Decision> = emptyMap(),
        favorites: Set<Long> = emptySet(),
        albums: List<AlbumRecord> = emptyList(),
    ) = widgetPool(items, decisions, source, favorites, albums).map { it.id }

    @Test
    fun `all takes every photo, screenshots too, and never a video`() {
        assertEquals(listOf(1L, 2L, 3L, 4L), pool(WidgetSource(all = true)))
    }

    @Test
    fun `all ignores the other choices`() {
        assertEquals(listOf(1L, 2L, 3L, 4L), pool(WidgetSource(all = true, categories = emptySet(), favorites = true)))
    }

    @Test
    fun `categories are joined, and screenshots only come in through all`() {
        assertEquals(listOf(1L, 4L), pool(WidgetSource())) // the default: camera and instagram
        assertEquals(listOf(2L), pool(WidgetSource(categories = setOf(Category.WhatsApp))))
        assertEquals(emptyList<Long>(), pool(WidgetSource(categories = setOf(Category.Videos))).filter { it == 5L })
    }

    @Test
    fun `an album and the favourites add their photos to the categories`() {
        val albums = listOf(AlbumRecord("Viagem", null, setOf(3L)))

        val source = WidgetSource(categories = setOf(Category.Camera), albums = setOf("viagem"), favorites = true)

        assertEquals(listOf(1L, 2L, 3L), pool(source, favorites = setOf(2L), albums = albums))
    }

    @Test
    fun `the trash never gives photos and only kept narrows to the kept`() {
        assertEquals(listOf(4L), pool(WidgetSource(), decisions = mapOf(1L to Decision.TRASH)))
        assertEquals(listOf(4L), pool(WidgetSource(onlyKept = true), decisions = mapOf(4L to Decision.KEEP, 1L to Decision.TRASH)))
    }

    @Test
    fun `a photo is drawn from the pool, not the one on show while there is another`() {
        val pool = listOf(camera, whatsapp)

        repeat(20) { assertEquals(2L, pickPhoto(pool, excludeId = 1L, Random(it))?.id) }
    }

    @Test
    fun `a single photo is drawn again and an empty pool gives none`() {
        assertEquals(1L, pickPhoto(listOf(camera), excludeId = 1L, Random(1))?.id)
        assertNull(pickPhoto(emptyList(), excludeId = null, Random(1)))
    }
}
