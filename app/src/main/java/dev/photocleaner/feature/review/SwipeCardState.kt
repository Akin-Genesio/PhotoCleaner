// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs

/** Right keeps the photo, left sends it to the trash. */
enum class SwipeDirection { Left, Right }

/** Fraction of the card width the user must drag before releasing commits the decision. */
const val SwipeThresholdFraction = 0.25f

/** A drag shorter than this fraction of the width is not considered a deliberate direction. */
private const val PullBackSlopFraction = 0.05f

/**
 * Decides what releasing the card means.
 *
 * - A fast fling decides by its direction, unless it goes against a noticeable drag (the user is pulling the card back).
 * - A slow release decides only if the card was dragged past [SwipeThresholdFraction] of [width].
 * - Anything else returns null: the card springs back.
 *
 * @param offset horizontal displacement of the card in px (positive is right).
 * @param velocity horizontal release velocity in px/s (positive is right).
 */
fun resolveSwipe(offset: Float, velocity: Float, width: Float, velocityThreshold: Float): SwipeDirection? {
    if (width <= 0f) return null

    if (abs(velocity) >= velocityThreshold) {
        val byVelocity = if (velocity > 0f) SwipeDirection.Right else SwipeDirection.Left
        val draggedAgainst = abs(offset) > width * PullBackSlopFraction &&
            (offset > 0f) != (byVelocity == SwipeDirection.Right)
        return if (draggedAgainst) null else byVelocity
    }

    return if (abs(offset) >= width * SwipeThresholdFraction) {
        if (offset > 0f) SwipeDirection.Right else SwipeDirection.Left
    } else {
        null
    }
}

/**
 * Drag and animation state of the top card. The card, the buttons and the card underneath all read it,
 * so it lives above them. [widthPx] is read lazily because the width is only known after layout.
 */
@Stable
class SwipeCardState(private val widthPx: () -> Float) {

    private val offset = Animatable(0f)
    private var decided = false

    val offsetX: Float get() = offset.value

    /** −1..1, where ±1 means the commit threshold has been reached. */
    val progress: Float
        get() {
            val width = widthPx()
            return if (width <= 0f) 0f else (offset.value / (width * SwipeThresholdFraction)).coerceIn(-1f, 1f)
        }

    /** True once the card is leaving the screen; buttons use it to avoid a second decision. */
    var isBusy by mutableStateOf(false)
        private set

    suspend fun dragBy(delta: Float) {
        if (!decided) offset.snapTo(offset.value + delta)
    }

    /**
     * Called when the finger lifts. Animates the card out or back.
     * @return the direction if the card left the screen (the caller records the decision), null if it sprang back.
     */
    suspend fun settle(velocity: Float, velocityThreshold: Float): SwipeDirection? {
        if (decided) return null
        val direction = resolveSwipe(offset.value, velocity, widthPx(), velocityThreshold)
        if (direction == null) {
            offset.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow))
            return null
        }
        return exit(direction)
    }

    /** Same exit animation as a gesture, for the green and red buttons. */
    suspend fun swipe(direction: SwipeDirection): SwipeDirection? = if (decided) null else exit(direction)

    private suspend fun exit(direction: SwipeDirection): SwipeDirection {
        decided = true
        isBusy = true
        val distance = widthPx() * 1.5f
        offset.animateTo(
            targetValue = if (direction == SwipeDirection.Right) distance else -distance,
            animationSpec = tween(durationMillis = 240, easing = FastOutLinearInEasing),
        )
        return direction
    }
}
