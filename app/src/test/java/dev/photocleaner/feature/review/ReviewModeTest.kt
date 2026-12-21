// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import dev.photocleaner.domain.model.Category
import dev.photocleaner.domain.model.MediaFilter
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.YearMonth

class ReviewModeTest {

    @Test
    fun `the favourites open as a grid`() {
        assertEquals(ReviewMode.Gallery, defaultReviewMode(MediaFilter.Favorites))
    }

    @Test
    fun `an album opens as a grid`() {
        assertEquals(ReviewMode.Gallery, defaultReviewMode(MediaFilter.InAlbum("Viagem")))
    }

    @Test
    fun `every other choice opens in the swipe review`() {
        listOf(MediaFilter.All, MediaFilter.InCategory(Category.Camera), MediaFilter.Month(YearMonth.of(2026, 5))).forEach {
            assertEquals("for $it", ReviewMode.Selection, defaultReviewMode(it))
        }
    }
}
