// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.repository

import java.time.YearMonth

/** What the app remembers about the user's progress as a reviewer, so a level or a congratulation is never lost or repeated. */
interface ReviewerLog {
    /** The most items ever counted as reviewed: the level does not drop if items go back to review later. */
    var highestReviewed: Int

    /** True once every item on the phone has been reviewed. */
    var master: Boolean

    /** The highest milestone (200, 1,000 or 2,000 reviewed items) already congratulated; 0 for none. */
    var celebratedMilestone: Int

    /** True once the user was congratulated for reviewing everything. */
    var allCelebrated: Boolean

    fun monthCelebrated(month: YearMonth): Boolean

    fun markMonthCelebrated(month: YearMonth)
}

/** Remembers nothing beyond the process: for tests and screens that do not care about the reviewer. */
class InMemoryReviewerLog : ReviewerLog {
    override var highestReviewed = 0
    override var master = false
    override var celebratedMilestone = 0
    override var allCelebrated = false
    private val months = HashSet<YearMonth>()

    override fun monthCelebrated(month: YearMonth) = month in months

    override fun markMonthCelebrated(month: YearMonth) {
        months += month
    }
}
