// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data.media

import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.testing.photo
import dev.photocleaner.testing.video
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaSortTest {

    private fun ids(items: List<MediaItem>) = items.map { it.id }

    @Test
    fun `newest first by date`() {
        val sorted = listOf(
            photo(1, null, takenMillis = 1_000),
            photo(2, null, takenMillis = 3_000),
            photo(3, null, takenMillis = 2_000),
        ).newestFirst()

        assertEquals(listOf(2L, 3L, 1L), ids(sorted))
    }

    @Test
    fun `a photo whose date came from date added is placed by that date, not last`() {
        // The source already turns a missing date taken into date added * 1000, so such a photo is
        // just a photo with that date. A recent WhatsApp image must not trail a camera photo from long ago.
        val oldCameraPhoto = photo(1, "DCIM/Camera/", takenMillis = 1_000_000)
        val recentWhatsappImage = photo(2, "WhatsApp/Media/WhatsApp Images/", takenMillis = 9_000_000)

        val sorted = listOf(oldCameraPhoto, recentWhatsappImage).newestFirst()

        assertEquals(listOf(2L, 1L), ids(sorted))
    }

    @Test
    fun `equal dates keep the most recently indexed photo first`() {
        val sorted = listOf(
            photo(5, null, takenMillis = 7_000),
            photo(9, null, takenMillis = 7_000),
            photo(7, null, takenMillis = 7_000),
        ).newestFirst()

        assertEquals(listOf(9L, 7L, 5L), ids(sorted))
    }

    @Test
    fun `sorting an empty gallery is fine`() {
        assertEquals(emptyList<Long>(), ids(emptyList<MediaItem>().newestFirst()))
    }

    @Test
    fun `photos and videos are ordered together by date`() {
        val sorted = listOf(
            photo(1, null, takenMillis = 1_000),
            video(2, takenMillis = 3_000),
            photo(3, null, takenMillis = 2_000),
        ).newestFirst()

        assertEquals(listOf(2L, 3L, 1L), ids(sorted))
    }
}
