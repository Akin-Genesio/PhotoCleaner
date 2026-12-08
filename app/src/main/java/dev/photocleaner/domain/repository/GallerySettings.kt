package dev.photocleaner.domain.repository

/** Fewest and most columns the gallery grid can have; fewer columns mean bigger thumbnails. */
const val MIN_GRID_COLUMNS = 2
const val MAX_GRID_COLUMNS = 7

/** What the grid starts with, and what an unreadable saved value falls back to. */
const val DEFAULT_GRID_COLUMNS = 3

/** What the user picked in the gallery that should be there next time the app opens. */
interface GallerySettings {
    /** Columns of the grid, always within [MIN_GRID_COLUMNS]..[MAX_GRID_COLUMNS]. Setting it saves it. */
    var columns: Int
}
