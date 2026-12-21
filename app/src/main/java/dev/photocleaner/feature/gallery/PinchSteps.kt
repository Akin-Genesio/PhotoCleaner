// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.gallery

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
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

/**
 * Two fingers change the grid's columns through [onColumns] (opening them makes thumbnails bigger,
 * closing makes them smaller); one finger is left alone, so scrolling and tapping work as usual.
 */
@Composable
fun Modifier.pinchToZoom(columns: Int, onColumns: (Int) -> Unit): Modifier {
    // The gesture below lives as long as the modifier, so it reads the latest values through these.
    val latestColumns by rememberUpdatedState(columns)
    val latestOnColumns by rememberUpdatedState(onColumns)
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val steps = PinchSteps(latestColumns)
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.size >= 2) {
                    val next = steps.onScale(event.calculateZoom())
                    if (next != latestColumns) latestOnColumns(next)
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
            } while (event.changes.any { it.pressed })
        }
    }
}
