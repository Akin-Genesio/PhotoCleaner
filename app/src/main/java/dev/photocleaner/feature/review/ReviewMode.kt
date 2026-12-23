// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import androidx.compose.runtime.Composable

import dev.photocleaner.domain.model.MediaFilter

/** How a choice (all, a category, a month) is shown: one by one with swipes, or as a grid. */
enum class ReviewMode {
    /** Swipe through the photos still to review. The default, except for the favourites. */
    Selection,

    /** Every item at a glance, in a grid. */
    Gallery,
}

/** The mode a choice opens in: the grid for "Favoritas" and the albums, which are there to be looked at; the swipe review for the rest. */
fun defaultReviewMode(filter: MediaFilter): ReviewMode =
    if (filter == MediaFilter.Favorites || filter is MediaFilter.InAlbum) ReviewMode.Gallery else ReviewMode.Selection

/**
 * How a [ReviewScreen] is framed by the place it is shown in: the title, where "back" goes (nowhere on a place of the bottom bar,
 * so [onBack] is null and there is no arrow), the mode it opens in, and optionally chips under the toggle.
 */
class ReviewChrome(
    val title: String,
    val onBack: (() -> Unit)?,
    val initialMode: ReviewMode,
    val chips: (@Composable () -> Unit)? = null,
) {
    /** What leaving does (renaming or deleting an album, finishing the queue); nothing where there is nowhere to go. */
    val leave: () -> Unit get() = onBack ?: {}
}
