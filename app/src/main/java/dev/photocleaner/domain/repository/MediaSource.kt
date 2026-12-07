package dev.photocleaner.domain.repository

import dev.photocleaner.domain.model.MediaItem

interface MediaSource {
    /** Every photo and video on the device, newest first. */
    suspend fun loadMedia(): List<MediaItem>

    /** Which of [ids] still exist in the gallery; the rest were deleted, here or by another app. */
    suspend fun existingIds(ids: Collection<Long>): Set<Long>
}
