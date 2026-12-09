package dev.photocleaner.feature.review

import dev.photocleaner.domain.model.MediaFilter

/** How a choice (all, a category, a month) is shown: one by one with swipes, or as a grid. */
enum class ReviewMode {
    /** Swipe through the photos still to review. The default, except for the favourites. */
    Selection,

    /** Every item at a glance, in a grid. */
    Gallery,
}

/** The mode a choice opens in: the grid for "Favoritas", which is there to be looked at; the swipe review for the rest. */
fun defaultReviewMode(filter: MediaFilter): ReviewMode =
    if (filter == MediaFilter.Favorites) ReviewMode.Gallery else ReviewMode.Selection
