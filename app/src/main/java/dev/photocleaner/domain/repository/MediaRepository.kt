package dev.photocleaner.domain.repository

import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.GalleryStats
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.PreviousDecision
import kotlinx.coroutines.flow.Flow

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

    /** Every item the filter matches, decided or not, newest first: what the gallery grid shows. */
    suspend fun loadAll(filter: MediaFilter): List<MediaItem>

    /** The decision of every decided item, kept up to date. Items without a decision are absent. */
    fun observeDecisions(): Flow<Map<Long, Decision>>

    /** Gives all [items] the same [decision] in one go, and returns what each had before so it can be undone. */
    suspend fun decideAll(items: List<MediaItem>, decision: Decision): List<PreviousDecision>

    /** Puts every item back to the decision it had before [decideAll]. */
    suspend fun restoreDecisions(previous: List<PreviousDecision>)
}
