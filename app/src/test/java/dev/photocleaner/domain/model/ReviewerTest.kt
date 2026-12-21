// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewerTest {

    @Test
    fun `before 200 reviewed items the reviewer is a beginner, from the very first`() {
        assertEquals(ReviewerLevel.Beginner, reviewerLevel(0, allReviewed = false))
        assertEquals(ReviewerLevel.Beginner, reviewerLevel(199, allReviewed = false))
    }

    @Test
    fun `before 1000 it is intermediate and before that, after 200`() {
        assertEquals(ReviewerLevel.Intermediate, reviewerLevel(200, allReviewed = false))
        assertEquals(ReviewerLevel.Intermediate, reviewerLevel(999, allReviewed = false))
    }

    @Test
    fun `from 1000 on it is advanced, and stays so until everything is reviewed`() {
        assertEquals(ReviewerLevel.Advanced, reviewerLevel(1000, allReviewed = false))
        assertEquals(ReviewerLevel.Advanced, reviewerLevel(1999, allReviewed = false))
        assertEquals(ReviewerLevel.Advanced, reviewerLevel(2000, allReviewed = false))
        assertEquals(ReviewerLevel.Advanced, reviewerLevel(50_000, allReviewed = false))
    }

    @Test
    fun `reviewing everything makes a master, even with few items`() {
        assertEquals(ReviewerLevel.Master, reviewerLevel(12, allReviewed = true))
        assertEquals(ReviewerLevel.Master, reviewerLevel(5_000, allReviewed = true))
    }
}
