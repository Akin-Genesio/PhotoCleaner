// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dev.photocleaner.platform.uri

/**
 * The single video player of the review screen. Only the card on top plays, so one ExoPlayer is
 * enough: moving to the next video just loads a new item into it.
 *
 * It is created the first time a video needs it (a photos-only session never pays for a player)
 * and released when the screen goes away.
 *
 * Sound starts off. While muted the player does not take audio focus, so a video playing silently
 * does not stop the user's music; turning the sound on asks for focus.
 */
class ReviewPlayer(private val context: Context) {

    /** The underlying player, or null until the first video is shown. Observable, so the surface appears once it exists. */
    var player: ExoPlayer? by mutableStateOf(null)
        private set

    /** True when the current video could not be played. Reset each time a new video is shown. */
    var failed: Boolean by mutableStateOf(false)
        private set

    private var muted = true

    /** The video the player was last told to show; null for a photo or nothing. */
    private var shown: Uri? = null

    /**
     * Makes the player match the card on top: [uri] is the video to show (null when the card is a
     * photo), [playing] whether it runs, [muted] whether it is silent. Safe to call again with the
     * same values; only what changed has an effect.
     */
    fun bind(uri: Uri?, playing: Boolean, muted: Boolean) {
        if (uri != shown) {
            shown = uri
            if (uri == null) stop() else show(uri)
        }
        setMuted(muted)
        setPlaying(uri != null && playing)
    }

    private fun show(uri: Uri) {
        failed = false
        val exo = player ?: create()
        exo.setMediaItem(MediaItem.fromUri(uri))
        exo.prepare()
    }

    /** The card on top is a photo: nothing should keep decoding in the background. */
    private fun stop() {
        failed = false
        player?.apply {
            stop()
            clearMediaItems()
        }
    }

    private fun setPlaying(play: Boolean) {
        player?.playWhenReady = play
    }

    private fun setMuted(muted: Boolean) {
        this.muted = muted
        player?.let { apply(it) }
    }

    fun release() {
        player?.release()
        player = null
        shown = null
    }

    private fun create(): ExoPlayer = ExoPlayer.Builder(context).build().also { exo ->
        exo.repeatMode = Player.REPEAT_MODE_ONE
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                failed = true
            }
        })
        apply(exo)
        player = exo
    }

    private fun apply(exo: ExoPlayer) {
        exo.volume = if (muted) 0f else 1f
        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        exo.setAudioAttributes(attributes, /* handleAudioFocus = */ !muted)
    }
}

@Composable
fun rememberReviewPlayer(): ReviewPlayer {
    val context = LocalContext.current
    val holder = remember { ReviewPlayer(context.applicationContext) }
    DisposableEffect(holder) { onDispose { holder.release() } }
    return holder
}
