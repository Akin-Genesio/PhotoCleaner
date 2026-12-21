// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.reviewer

import dev.photocleaner.domain.model.Celebration
import dev.photocleaner.domain.model.MonthStat
import dev.photocleaner.domain.model.ReviewerLevel
import dev.photocleaner.domain.repository.InMemoryReviewerLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class ReviewerProgressTest {

    private val log = InMemoryReviewerLog()
    private val progress = ReviewerProgress(log)
    private val december = YearMonth.of(2026, 12)

    @Test
    fun `reaching 200 celebrates once, and the reviewer is now intermediate`() {
        assertTrue(progress.onProgress(199, null, null).isEmpty())

        assertEquals(listOf(Celebration.Milestone(200, ReviewerLevel.Intermediate)), progress.onProgress(200, null, null))

        assertTrue(progress.onProgress(201, null, null).isEmpty())
    }

    @Test
    fun `1000 and 2000 are celebrated too, the first moving to advanced and the second staying there`() {
        progress.onProgress(200, null, null)

        assertEquals(listOf(Celebration.Milestone(1000, ReviewerLevel.Advanced)), progress.onProgress(1000, null, null))
        assertEquals(listOf(Celebration.Milestone(2000, ReviewerLevel.Advanced)), progress.onProgress(2000, null, null))
        assertTrue(progress.onProgress(2001, null, null).isEmpty())
    }

    @Test
    fun `someone far along hears only about the highest milestone, with the real count`() {
        assertEquals(listOf(Celebration.Milestone(5000, ReviewerLevel.Advanced)), progress.onProgress(5000, null, null))
        assertTrue(progress.onProgress(5001, null, null).isEmpty())
    }

    @Test
    fun `a finished month is celebrated once, with its items and the level`() {
        val month = MonthStat(december, total = 40, pending = 0)

        assertEquals(listOf(Celebration.MonthDone(december, 40, ReviewerLevel.Beginner)), progress.onProgress(40, month, null))

        assertTrue(progress.onProgress(41, month, null).isEmpty())
    }

    @Test
    fun `finishing everything is celebrated once as the master level, without a separate milestone`() {
        assertEquals(listOf(Celebration.AllDone(300)), progress.onProgress(300, null, allDoneItems = 300))

        assertTrue(progress.onProgress(300, null, allDoneItems = 300).isEmpty())
        assertTrue("the 200 passed on the way is not announced later", progress.onProgress(301, null, null).isEmpty())
    }

    @Test
    fun `everything and a month at once come in order, everything first`() {
        val found = progress.onProgress(300, MonthStat(december, 30, 0), allDoneItems = 300)

        assertEquals(listOf(Celebration.AllDone(300), Celebration.MonthDone(december, 30, ReviewerLevel.Master)), found)
    }

    @Test
    fun `a milestone and a month at once come milestone first`() {
        val found = progress.onProgress(200, MonthStat(december, 30, 0), allDoneItems = null)

        assertEquals(
            listOf(Celebration.Milestone(200, ReviewerLevel.Intermediate), Celebration.MonthDone(december, 30, ReviewerLevel.Intermediate)),
            found,
        )
    }

    @Test
    fun `the level does not drop when items go back to review`() {
        progress.status(300, allReviewed = false)

        val status = progress.status(100, allReviewed = false)

        assertEquals(300, status.reviewed)
        assertEquals(ReviewerLevel.Intermediate, status.level)
    }

    @Test
    fun `once everything was reviewed the user stays a master even if new photos arrive`() {
        progress.status(300, allReviewed = true)

        assertEquals(ReviewerLevel.Master, progress.status(300, allReviewed = false).level)
    }

    @Test
    fun `a new user is a beginner with nothing reviewed`() {
        val status = progress.status(0, allReviewed = false)

        assertEquals(ReviewerLevel.Beginner, status.level)
        assertEquals(0, status.reviewed)
    }
}
