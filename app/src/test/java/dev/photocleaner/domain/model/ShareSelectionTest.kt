// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import dev.photocleaner.testing.photos
import dev.photocleaner.testing.video
import org.junit.Assert.assertEquals
import org.junit.Test

class ShareSelectionTest {

    @Test
    fun `photos share as images, videos as videos, a mix as anything`() {
        assertEquals("image/*", shareMimeType(photos(1)))
        assertEquals("image/*", shareMimeType(photos(1, 2)))
        assertEquals("video/*", shareMimeType(listOf(video(3), video(4))))
        assertEquals("*/*", shareMimeType(photos(1) + video(2)))
    }

    @Test
    fun `no more than the limit is shared, from the start of the selection`() {
        val many = photos(*LongArray(MAX_SHARE_ITEMS + 5) { it + 1L })
        val shared = shareable(many)
        assertEquals(MAX_SHARE_ITEMS, shared.size)
        assertEquals(many.first().id, shared.first().id)
        assertEquals(photos(1, 2), shareable(photos(1, 2)))
    }
}
