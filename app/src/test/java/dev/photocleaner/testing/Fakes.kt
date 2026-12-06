package dev.photocleaner.testing

import dev.photocleaner.data.db.DecisionDao
import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.data.media.MediaSource
import dev.photocleaner.model.Decision
import dev.photocleaner.model.MediaItem
import kotlinx.coroutines.CompletableDeferred

/** Photos with distinct, predictable fields so tests can check exactly what gets saved. */
fun photos(vararg ids: Long) = ids.map {
    MediaItem(id = it, dateTakenMillis = it * 1000, sizeBytes = it * 100, mimeType = "image/jpeg", bucketName = "Camera")
}

/** A photo in a given folder, for tests about categories and months. */
fun photo(id: Long, relativePath: String?, album: String? = null, takenMillis: Long = id * 1000) = MediaItem(
    id = id,
    dateTakenMillis = takenMillis,
    sizeBytes = id * 100,
    mimeType = "image/jpeg",
    bucketName = album,
    relativePath = relativePath,
)

class FakeMediaSource(var items: List<MediaItem> = emptyList()) : MediaSource {
    var failWith: Exception? = null

    override suspend fun loadImages(): List<MediaItem> {
        failWith?.let { throw it }
        return items
    }
}

/** In-memory stand-in for the Room DAO, with hooks to fail or hold back writes. */
class FakeDecisionDao : DecisionDao {
    val rows = LinkedHashMap<Long, DecisionEntity>()

    /** The next this-many writes (upsert or delete) throw. */
    var failNextWrites = 0

    /** While set, upserts suspend until it completes. */
    var upsertGate: CompletableDeferred<Unit>? = null

    override suspend fun upsert(entity: DecisionEntity) {
        upsertGate?.await()
        failIfRequested()
        rows[entity.mediaId] = entity
    }

    override suspend fun delete(mediaId: Long) {
        failIfRequested()
        rows.remove(mediaId)
    }

    override suspend fun decidedIds(): List<Long> = rows.keys.toList()

    override suspend fun count(decision: Decision): Int = rows.values.count { it.decision == decision }

    private fun failIfRequested() {
        if (failNextWrites > 0) {
            failNextWrites--
            throw IllegalStateException("simulated write failure")
        }
    }
}
