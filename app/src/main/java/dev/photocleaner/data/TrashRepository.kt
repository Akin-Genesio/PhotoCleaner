package dev.photocleaner.data

import dev.photocleaner.data.db.DecisionDao
import dev.photocleaner.data.media.MediaSource
import dev.photocleaner.model.Decision
import dev.photocleaner.model.MediaType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * A photo or video in the trash. Its picture is loaded from the gallery by id; only the facts needed
 * here are kept. The [type] is needed to address it: photos and videos live in different collections.
 */
data class TrashItem(
    val mediaId: Long,
    val sizeBytes: Long,
    val decidedAt: Long,
    val type: MediaType = MediaType.IMAGE,
)

/**
 * The photos the user marked for deletion, and what happens to them: restoring them to the review
 * queue, or recording that they were deleted for good.
 *
 * This class never deletes a file. The deletion itself is a system request the user confirms on
 * screen; afterwards [markDeleted] only records what the system actually removed.
 */
class TrashRepository(
    private val source: MediaSource,
    private val decisions: DecisionDao,
) {

    /** Photos in the trash, most recently decided first. */
    fun observeTrash(): Flow<List<TrashItem>> = decisions.observe(Decision.TRASH)
        .map { rows -> rows.map { TrashItem(it.mediaId, it.sizeBytes, it.decidedAt, it.mediaType) } }

    fun observeTrashCount(): Flow<Int> = decisions.observeCount(Decision.TRASH)

    /** Total size of everything deleted for good so far. */
    fun observeFreedBytes(): Flow<Long> = decisions.observeBytes(Decision.DELETED)

    /** Forgets the decision: the photo goes back to the review queue as not yet decided. */
    suspend fun restore(ids: Collection<Long>) {
        for (chunk in ids.chunked(IDS_PER_QUERY)) decisions.deleteWhere(chunk, Decision.TRASH)
    }

    /** Records that these photos are gone. Only photos still in the trash change; the size stays for "space freed". */
    suspend fun markDeleted(ids: Collection<Long>) {
        for (chunk in ids.chunked(IDS_PER_QUERY)) decisions.move(chunk, Decision.TRASH, Decision.DELETED)
    }

    suspend fun existingIds(ids: Collection<Long>): Set<Long> = source.existingIds(ids)

    /**
     * Drops trash entries whose photo no longer exists (another app deleted it), so they do not
     * show up blank or end up in a delete request. Those photos were not freed by this app, so
     * nothing is added to "space freed".
     *
     * Only call this when the app can see the whole gallery. With partial access, photos the user
     * did not share look "missing" and their decisions would be thrown away.
     */
    suspend fun pruneMissing() {
        val inTrash = decisions.observe(Decision.TRASH).first().map { it.mediaId }
        if (inTrash.isEmpty()) return
        val existing = source.existingIds(inTrash)
        restore(inTrash.filter { it !in existing })
    }
}

// Room expands `IN (:ids)` into one bound variable per id, and SQLite limits how many one statement may have.
private const val IDS_PER_QUERY = 500
