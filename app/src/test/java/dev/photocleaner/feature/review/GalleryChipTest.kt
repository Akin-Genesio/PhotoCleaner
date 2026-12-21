// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import dev.photocleaner.domain.model.Category
import dev.photocleaner.domain.model.MediaFilter
import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryChipTest {

    @Test
    fun `each chip narrows the gallery to a choice that already exists`() {
        assertEquals(MediaFilter.All, GalleryChip.All.filter)
        assertEquals(MediaFilter.InCategory(Category.Videos), GalleryChip.Videos.filter)
        assertEquals(MediaFilter.InCategory(Category.Screenshots), GalleryChip.Screenshots.filter)
        assertEquals(MediaFilter.Favorites, GalleryChip.Favorites.filter)
    }

    @Test
    fun `the first chip is the whole gallery and the chips are all different`() {
        assertEquals(GalleryChip.All, GalleryChip.entries.first())
        assertEquals(GalleryChip.entries.size, GalleryChip.entries.map { it.filter }.toSet().size)
    }
}
