// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.platform.uri

/** What the video card needs to play: the player, the sound and pause state, and how to toggle them. */
@Stable
class VideoPlayback internal constructor(
    val player: ReviewPlayer,
    private val mutedState: MutableState<Boolean>,
    private val pausedState: MutableState<Boolean>,
) {
    val muted: Boolean get() = mutedState.value
    val paused: Boolean get() = pausedState.value

    fun toggleMuted() {
        mutedState.value = !mutedState.value
    }

    fun togglePaused() {
        pausedState.value = !pausedState.value
    }
}

/**
 * Plays the video on top of the review, if the top card is one, and keeps the player in step with it.
 * The sound choice is kept across videos (and across rotation); a pause applies to one video only; the
 * video stops when the app leaves the foreground.
 */
@Composable
fun rememberVideoPlayback(current: MediaItem): VideoPlayback {
    val player = rememberReviewPlayer()
    val muted = rememberSaveable { mutableStateOf(true) }
    val paused = remember(current.id) { mutableStateOf(false) }
    val resumed = remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        resumed.value = true
        onPauseOrDispose { resumed.value = false } // a video must not keep playing behind another app
    }
    LaunchedEffect(current.id, paused.value, resumed.value, muted.value) {
        player.bind(
            uri = if (current.isVideo) current.uri else null,
            playing = !paused.value && resumed.value,
            muted = muted.value,
        )
    }
    return remember(player, current.id) { VideoPlayback(player, muted, paused) }
}
