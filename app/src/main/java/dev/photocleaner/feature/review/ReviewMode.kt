package dev.photocleaner.feature.review

/** How a choice (all, a category, a month) is shown: one by one with swipes, or as a grid. */
enum class ReviewMode {
    /** Swipe through the photos still to review. The default. */
    Selection,

    /** Every item at a glance, in a grid. */
    Gallery,
}
