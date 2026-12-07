package dev.photocleaner.data

import dev.photocleaner.data.db.DecisionDao
import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.data.media.MediaSource
import dev.photocleaner.model.Decision
import dev.photocleaner.model.MediaFilter
import dev.photocleaner.model.MediaItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneId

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

/**
 * Joins the gallery (MediaStore) with the saved decisions (Room).
 *
 * Filtering happens in memory on the whole gallery: MediaStore cannot group rows through a
 * ContentResolver, and only metadata is loaded, so one list serves the queue and every count.
 *
 * @param zone the time zone used to decide which month a photo belongs to; read on every call
 *   because the phone's zone can change while the app is open.
 * @param computation where the filtering and counting over the whole gallery runs. Classifying
 *   ~11,000 photos is too much for the UI thread; tests pass an immediate dispatcher instead.
 */
class MediaRepository(
    private val source: MediaSource,
    private val decisions: DecisionDao,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) {

    suspend fun loadQueue(filter: MediaFilter = MediaFilter.All): MediaQueue {
        val zone = zone()
        val items = source.loadMedia()
        val decided = decisions.decidedIds()
        val kept = decisions.count(Decision.KEEP)
        val trashed = decisions.count(Decision.TRASH)
        return withContext(computation) {
            val inFilter = items.filter { filter.matches(it, zone) }
            val decidedSet = decided.toHashSet()
            MediaQueue(
                pending = inFilter.filter { it.id !in decidedSet },
                total = inFilter.size,
                kept = kept,
                trashed = trashed,
            )
        }
    }

    /** Totals and "still to review" for the home screen buttons and the month list. */
    suspend fun loadStats(): GalleryStats {
        val zone = zone()
        val items = source.loadMedia()
        val decided = decisions.decidedIds()
        return withContext(computation) { computeGalleryStats(items, decided.toHashSet(), zone) }
    }

    suspend fun decide(item: MediaItem, decision: Decision) {
        decisions.upsert(
            DecisionEntity(
                mediaId = item.id,
                decision = decision,
                sizeBytes = item.sizeBytes,
                dateTakenMillis = item.dateTakenMillis,
                bucketName = item.bucketName,
                decidedAt = clock(),
                mediaType = item.type,
            ),
        )
    }

    suspend fun undo(item: MediaItem) {
        decisions.delete(item.id)
    }
}
