package dev.photocleaner.feature.gallery

import dev.photocleaner.domain.repository.MAX_GRID_COLUMNS
import dev.photocleaner.domain.repository.MIN_GRID_COLUMNS

/** How much a pinch has to open to make the thumbnails one step bigger (one column less). */
private const val OPEN_STEP = 1.3f

/** How much a pinch has to close to make the thumbnails one step smaller (one column more). */
private const val CLOSE_STEP = 0.77f

/**
 * Turns a pinch into grid steps. Feed it the scale of each gesture event (above 1 = fingers moving
 * apart); it adds them up and, each time the total crosses a step, changes the column count by one,
 * never going outside [MIN_GRID_COLUMNS]..[MAX_GRID_COLUMNS].
 */
class PinchSteps(var columns: Int) {

    private var accumulated = 1f

    /** Adds one event's [factor] and returns the column count after it. */
    fun onScale(factor: Float): Int {
        if (factor <= 0f) return columns
        accumulated *= factor
        while (accumulated >= OPEN_STEP && columns > MIN_GRID_COLUMNS) {
            columns--
            accumulated /= OPEN_STEP
        }
        while (accumulated <= CLOSE_STEP && columns < MAX_GRID_COLUMNS) {
            columns++
            accumulated /= CLOSE_STEP
        }
        // At a limit, pinching further changes nothing and must not be "stored" for the way back.
        if (columns == MIN_GRID_COLUMNS && accumulated > 1f) accumulated = 1f
        if (columns == MAX_GRID_COLUMNS && accumulated < 1f) accumulated = 1f
        return columns
    }
}
