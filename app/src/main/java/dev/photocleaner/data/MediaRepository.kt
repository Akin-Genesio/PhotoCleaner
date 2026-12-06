package dev.photocleaner.data

import dev.photocleaner.data.db.DecisionDao
import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.data.media.MediaSource
import dev.photocleaner.model.Decision
import dev.photocleaner.model.MediaItem

/**
 * @property pending photos still to review, newest first.
 * @property total photos in the gallery right now (decided or not); decisions about photos that
 *   no longer exist are not counted.
 * @property kept decisions recorded as keep, over all sessions.
 * @property trashed decisions recorded as trash, over all sessions.
 */
data class MediaQueue(
    val pending: List<MediaItem>,
    val total: Int,
    val kept: Int,
    val trashed: Int,
)

/** Joins the gallery (MediaStore) with the saved decisions (Room). */
class MediaRepository(
    private val source: MediaSource,
    private val decisions: DecisionDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    suspend fun loadQueue(): MediaQueue {
        val items = source.loadImages()
        val decided = decisions.decidedIds().toHashSet()
        return MediaQueue(
            pending = items.filter { it.id !in decided },
            total = items.size,
            kept = decisions.count(Decision.KEEP),
            trashed = decisions.count(Decision.TRASH),
        )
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
            ),
        )
    }

    suspend fun undo(item: MediaItem) {
        decisions.delete(item.id)
    }
}
