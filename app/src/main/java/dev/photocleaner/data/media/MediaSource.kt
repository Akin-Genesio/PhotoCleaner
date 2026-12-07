package dev.photocleaner.data.media

import dev.photocleaner.model.MediaItem

interface MediaSource {
    /** All photos on the device, newest first. */
    suspend fun loadImages(): List<MediaItem>

    /** Which of [ids] still exist in the gallery; the rest were deleted, here or by another app. */
    suspend fun existingIds(ids: Collection<Long>): Set<Long>
}
