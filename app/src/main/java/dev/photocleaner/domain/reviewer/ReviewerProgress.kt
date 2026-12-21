// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.reviewer

import dev.photocleaner.domain.model.Celebration
import dev.photocleaner.domain.model.MonthStat
import dev.photocleaner.domain.model.REVIEW_MILESTONES
import dev.photocleaner.domain.model.ReviewerStatus
import dev.photocleaner.domain.model.reviewerLevel
import dev.photocleaner.domain.repository.ReviewerLog

/**
 * The user's standing as a reviewer and the moments that deserve a congratulation: reaching 200, 1,000 and 2,000
 * reviewed items, finishing a month, finishing everything. Each is celebrated once, ever; what was celebrated and the
 * highest total are remembered in the [log].
 */
class ReviewerProgress(private val log: ReviewerLog) {

    /** Where the user stands given [reviewed] items reviewed; [allReviewed] when nothing is left to review. Updates the record. */
    fun status(reviewed: Int, allReviewed: Boolean): ReviewerStatus {
        if (reviewed > log.highestReviewed) log.highestReviewed = reviewed
        if (allReviewed) log.master = true
        val total = log.highestReviewed
        return ReviewerStatus(reviewerLevel(total, log.master), total)
    }

    /**
     * What to celebrate after a decision, in the order to show it: everything done, a milestone, a month done.
     * [finishedMonth] is the month whose last item was just reviewed, [allDoneItems] the number of items on the phone
     * when every one of them has been reviewed; both null when they did not happen. Someone who is already far along
     * hears only about the highest milestone reached, with the real count.
     */
    fun onProgress(reviewed: Int, finishedMonth: MonthStat?, allDoneItems: Int?): List<Celebration> {
        val status = status(reviewed, allReviewed = allDoneItems != null)
        val reachedMilestone = REVIEW_MILESTONES.lastOrNull { status.reviewed >= it } ?: 0
        val celebrations = ArrayList<Celebration>()
        if (allDoneItems != null && !log.allCelebrated) {
            celebrations += Celebration.AllDone(allDoneItems)
            log.allCelebrated = true
            // Everything is done: the milestones passed on the way are not worth a message of their own anymore.
            log.celebratedMilestone = maxOf(log.celebratedMilestone, reachedMilestone)
        } else if (reachedMilestone > log.celebratedMilestone) {
            celebrations += Celebration.Milestone(status.reviewed, status.level)
            log.celebratedMilestone = reachedMilestone
        }
        if (finishedMonth != null && !log.monthCelebrated(finishedMonth.month)) {
            celebrations += Celebration.MonthDone(finishedMonth.month, finishedMonth.total, status.level)
            log.markMonthCelebrated(finishedMonth.month)
        }
        return celebrations
    }
}
