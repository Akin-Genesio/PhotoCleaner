package dev.photocleaner.domain.repository

import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.GalleryStats
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaItem

/**
 * @property pending photos still to review, newest first.
 * @property total photos in the chosen filter right now (decided or not); decisions about photos
 *   that no longer exist are not counted.
 * @property kept decisions recorded as keep, over all sessions and all filters.
 * @property trashed decisions recorded as trash, over all sessions and all filters.
 */
data class MediaQueue(
    val pending: List<MediaItem>,
    val total: Int,
    val kept: Int,
    val trashed: Int,
)

/** The gallery joined with the saved decisions. */
interface MediaRepository {

    suspend fun loadQueue(filter: MediaFilter = MediaFilter.All): MediaQueue

    /** Totals and "still to review" for the home screen buttons and the month list. */
    suspend fun loadStats(): GalleryStats

    suspend fun decide(item: MediaItem, decision: Decision)

    suspend fun undo(item: MediaItem)
}
