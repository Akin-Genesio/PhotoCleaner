// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.photocleaner.R
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.ui.common.Fmt

/**
 * What a video card shows. Always a still frame (so the card is never empty while the video loads and
 * the card underneath costs almost nothing); on the top card the player draws over it.
 *
 * - Tapping the video pauses and resumes it.
 * - The speaker button turns the sound on and off.
 * - The duration sits in a corner.
 *
 * @param description what a screen reader says for the card; null for the card underneath.
 */
@OptIn(UnstableApi::class)
@Composable
fun BoxScope.VideoCardContent(
    item: MediaItem,
    poster: ImageRequest,
    description: String?,
    isTop: Boolean,
    playback: VideoPlayback,
) {
    AsyncImage(
        model = poster,
        contentDescription = description,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize(),
    )

    if (isTop) {
        // TextureView, not SurfaceView: the card rotates and moves, and a SurfaceView would not follow it.
        playback.player.player?.let { exo ->
            ContentFrame(
                player = exo,
                modifier = Modifier.fillMaxSize(),
                surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                contentScale = ContentScale.Fit,
                shutter = {}, // the poster underneath already fills the card until the first frame
            )
        }

        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = playback::togglePaused,
                ),
        )

        if (playback.paused) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = stringResource(R.string.video_paused),
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
            )
        }

        if (playback.player.failed) {
            Text(
                text = stringResource(R.string.video_error),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }

        SoundButton(
            muted = playback.muted,
            onClick = playback::toggleMuted,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp),
        )
    }

    DurationBadge(
        millis = item.durationMillis,
        modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(12.dp),
    )
}

@Composable
private fun DurationBadge(millis: Long, modifier: Modifier = Modifier) {
    val text = Fmt.duration(millis)
    val description = stringResource(R.string.video_duration_description, text)
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = Color.White,
        modifier = modifier
            .semantics { contentDescription = description }
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
private fun SoundButton(muted: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (muted) VolumeOffIcon else VolumeOnIcon,
            contentDescription = stringResource(if (muted) R.string.video_sound_on else R.string.video_sound_off),
            tint = Color.White,
            modifier = Modifier.size(24.dp),
        )
    }
}
