package dev.photocleaner.data.media

import dev.photocleaner.model.MediaItem

interface MediaSource {
    /** All photos on the device, newest first. */
    suspend fun loadImages(): List<MediaItem>
}
