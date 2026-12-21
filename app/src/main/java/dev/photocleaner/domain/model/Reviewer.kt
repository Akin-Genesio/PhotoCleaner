// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import java.time.YearMonth

/**
 * How much of the gallery the user has reviewed. Everyone starts as a [Beginner] and moves up with the number of items
 * reviewed (see [reviewerLevel]); [Master] is for reviewing every item on the phone.
 */
enum class ReviewerLevel { Beginner, Intermediate, Advanced, Master }

/** Reviewed items from which a reviewer is no longer a [ReviewerLevel.Beginner]. */
const val INTERMEDIATE_FROM = 200

/** Reviewed items from which a reviewer is no longer an [ReviewerLevel.Intermediate]. */
const val ADVANCED_FROM = 1000

/** The totals that earn a congratulation: 200, 1,000 and 2,000 reviewed items. */
val REVIEW_MILESTONES = listOf(INTERMEDIATE_FROM, ADVANCED_FROM, 2000)

/**
 * The level of someone who reviewed [reviewed] items: Beginner before 200, Intermediate before 1,000, Advanced after
 * that, until [allReviewed] (every item on the phone reviewed) makes a [ReviewerLevel.Master].
 */
fun reviewerLevel(reviewed: Int, allReviewed: Boolean): ReviewerLevel = when {
    allReviewed -> ReviewerLevel.Master
    reviewed < INTERMEDIATE_FROM -> ReviewerLevel.Beginner
    reviewed < ADVANCED_FROM -> ReviewerLevel.Intermediate
    else -> ReviewerLevel.Advanced
}

/** Where the user stands, for the home screen. */
data class ReviewerStatus(val level: ReviewerLevel, val reviewed: Int)

/** A moment worth a congratulation. [items] is what the message counts; [level] is the reviewer level at that moment. */
sealed interface Celebration {
    val items: Int
    val level: ReviewerLevel

    /** The user reached 200, 1,000 or 2,000 reviewed items: [items] is the real total at that moment. */
    data class Milestone(override val items: Int, override val level: ReviewerLevel) : Celebration

    /** Every item of [month] has been reviewed. */
    data class MonthDone(val month: YearMonth, override val items: Int, override val level: ReviewerLevel) : Celebration

    /** Every item on the phone has been reviewed. */
    data class AllDone(override val items: Int) : Celebration {
        override val level: ReviewerLevel get() = ReviewerLevel.Master
    }
}
