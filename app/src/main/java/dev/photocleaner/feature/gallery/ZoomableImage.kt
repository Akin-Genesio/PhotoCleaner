// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.gallery

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import coil3.compose.AsyncImage
import kotlin.math.max

/** How far a picture can be zoomed. */
private const val MAX_ZOOM = 5f

/** Where a double tap zooms to. */
private const val DOUBLE_TAP_ZOOM = 2.5f

/**
 * A picture that can be zoomed to compare details: two fingers pinch (1x to 5x), a double tap toggles
 * between 1x and 2.5x, and one finger pans once zoomed in. At 1x one finger is left alone, so the pager
 * around it still swipes to the next picture. The zoom resets when the picture is replaced.
 */
@Composable
internal fun ZoomableImage(model: Any, contentDescription: String?, modifier: Modifier = Modifier) {
    var zoom by remember(model) { mutableFloatStateOf(1f) }
    var pan by remember(model) { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    fun clamped(offset: Offset, scale: Float): Offset {
        val maxX = max(0f, size.width * (scale - 1f) / 2f)
        val maxY = max(0f, size.height * (scale - 1f) / 2f)
        return Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
    }

    AsyncImage(
        model = model,
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .fillMaxSize()
            // The zoomed picture must not paint over the title bar and buttons around the viewer.
            .clipToBounds()
            .onSizeChanged { size = it }
            .pointerInput(model) {
                detectTapGestures(
                    onDoubleTap = {
                        zoom = if (zoom > 1f) 1f else DOUBLE_TAP_ZOOM
                        pan = Offset.Zero
                    },
                )
            }
            .pointerInput(model) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        // Two fingers always zoom; one finger only pans once zoomed in, else the pager gets it.
                        if (event.changes.size >= 2 || zoom > 1f) {
                            val newZoom = (zoom * event.calculateZoom()).coerceIn(1f, MAX_ZOOM)
                            pan = clamped(pan + event.calculatePan(), newZoom)
                            zoom = newZoom
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer {
                scaleX = zoom
                scaleY = zoom
                translationX = pan.x
                translationY = pan.y
            },
    )
}
