// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import dev.photocleaner.domain.model.Celebration
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.MonthStat
import dev.photocleaner.domain.model.yearMonth
import dev.photocleaner.domain.repository.MediaRepository
import dev.photocleaner.domain.reviewer.ReviewerProgress
import java.time.ZoneId

/**
 * Decides, after each decision of the review, whether it deserves a congratulation. It hides how a finished month or a
 * finished gallery is found: that is only known from the repository's totals, which are read when the decided item was
 * the last of its month in the queue.
 */
class ReviewCelebrations(
    private val repository: MediaRepository,
    private val reviewer: ReviewerProgress,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    /**
     * What to celebrate after [decided]. [next] is what is left to review after it (null when nothing), [reviewed] the
     * items reviewed so far, and [flush] waits until the saves queued so far have run, so the totals are up to date.
     */
    suspend fun after(decided: MediaItem, next: MediaItem?, reviewed: Int, flush: suspend () -> Unit): List<Celebration> {
        val month = decided.yearMonth(zone())
        var finishedMonth: MonthStat? = null
        var allDoneItems: Int? = null
        if (next?.yearMonth(zone()) != month) {
            flush()
            val stats = repository.loadStats()
            finishedMonth = stats.months.firstOrNull { it.month == month && it.pending == 0 }
            allDoneItems = stats.all.total.takeIf { it > 0 && stats.all.pending == 0 }
        }
        return reviewer.onProgress(reviewed, finishedMonth, allDoneItems)
    }
}
