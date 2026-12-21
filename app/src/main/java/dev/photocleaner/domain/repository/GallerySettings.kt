// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.repository

import dev.photocleaner.domain.model.SortOrder

/** Fewest and most columns the gallery grid can have; fewer columns mean bigger thumbnails. */
const val MIN_GRID_COLUMNS = 2
const val MAX_GRID_COLUMNS = 7

/** What the grid starts with, and what an unreadable saved value falls back to. */
const val DEFAULT_GRID_COLUMNS = 3

/** [count] brought inside what the grid supports. */
fun clampGridColumns(count: Int): Int = count.coerceIn(MIN_GRID_COLUMNS, MAX_GRID_COLUMNS)

/** What the user picked in the gallery that should be there next time the app opens. */
interface GallerySettings {
    /**
     * Columns of the grid, always within [MIN_GRID_COLUMNS]..[MAX_GRID_COLUMNS]. Setting it saves it, and
     * a value outside the range is brought inside it: read the property back to know what stuck.
     */
    var columns: Int

    /** The order of the review and the grid; an unreadable saved value is newest first. */
    var sortOrder: SortOrder
}
