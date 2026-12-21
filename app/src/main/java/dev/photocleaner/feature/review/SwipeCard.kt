// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.photocleaner.R
import dev.photocleaner.ui.common.label
import dev.photocleaner.ui.theme.KeepGreen
import dev.photocleaner.ui.theme.TrashRed
import kotlin.math.abs
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private const val MaxRotationDegrees = 12f
private const val UnderCardMinScale = 0.92f
private val VelocityThreshold = 800.dp

/**
 * One photo card. The top card follows the finger; the card underneath ([isTop] = false) is static
 * and grows towards full size as the top card leaves, driven by the shared [swipe] state.
 *
 * @param onSwiped called after the exit animation finished, with the direction to record.
 * @param content the photo or video shown on the card; the card adds the drag and the keep/trash veils.
 */
@Composable
fun SwipeCard(
    swipe: SwipeCardState,
    isTop: Boolean,
    onSwiped: (SwipeDirection) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val velocityThreshold = with(LocalDensity.current) { VelocityThreshold.toPx() }

    // UNDISPATCHED applies each delta immediately instead of one frame later, so the card sticks to the finger.
    val draggableState = rememberDraggableState { delta ->
        scope.launch(start = CoroutineStart.UNDISPATCHED) { swipe.dragBy(delta) }
    }

    if (isTop) {
        val haptic = LocalHapticFeedback.current
        LaunchedEffect(swipe) {
            snapshotFlow { abs(swipe.progress) >= 1f }
                .distinctUntilChanged()
                .collect { crossed ->
                    if (crossed) haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                }
        }
    }

    // draggable sits before graphicsLayer on purpose: pointer input must read untransformed coordinates,
    // otherwise moving and rotating the card would feed back into the drag deltas.
    val dragModifier = if (isTop) {
        Modifier.draggable(
            state = draggableState,
            orientation = Orientation.Horizontal,
            onDragStopped = { velocity -> swipe.settle(velocity, velocityThreshold)?.let(onSwiped) },
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(dragModifier)
            .graphicsLayer {
                if (isTop) {
                    translationX = swipe.offsetX
                    rotationZ = (swipe.offsetX / size.width).coerceIn(-1f, 1f) * MaxRotationDegrees
                    transformOrigin = TransformOrigin(0.5f, 1f)
                } else {
                    val scale = UnderCardMinScale + (1f - UnderCardMinScale) * abs(swipe.progress)
                    scaleX = scale
                    scaleY = scale
                }
            }
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        content()
        if (isTop) {
            DirectionOverlay(
                color = KeepGreen,
                label = stringResource(R.string.action_keep).uppercase(),
                labelAlignment = Alignment.TopStart,
                labelRotation = -MaxRotationDegrees,
                intensity = { swipe.progress.coerceAtLeast(0f) },
            )
            DirectionOverlay(
                color = TrashRed,
                label = stringResource(R.string.action_trash).uppercase(),
                labelAlignment = Alignment.TopEnd,
                labelRotation = MaxRotationDegrees,
                intensity = { (-swipe.progress).coerceAtLeast(0f) },
            )
        }
    }
}

/** Colored veil and label that fade in as the card is dragged towards one side. */
@Composable
private fun DirectionOverlay(
    color: Color,
    label: String,
    labelAlignment: Alignment,
    labelRotation: Float,
    intensity: () -> Float,
) {
    // Alpha is read inside graphicsLayer so dragging only redraws this layer instead of recomposing.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = intensity() },
    ) {
        Box(Modifier.fillMaxSize().background(color.copy(alpha = 0.30f)))
        Text(
            text = label,
            color = color,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(labelAlignment)
                .padding(24.dp)
                .rotate(labelRotation)
                .background(Color.White.copy(alpha = 0.88f), RoundedCornerShape(8.dp))
                .border(3.dp, color, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}
