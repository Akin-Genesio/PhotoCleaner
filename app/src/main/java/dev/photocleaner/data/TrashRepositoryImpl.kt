// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import dev.photocleaner.data.db.DecisionDao
import dev.photocleaner.domain.repository.MediaSource
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.TrashItem
import dev.photocleaner.domain.repository.TrashRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Room-backed [TrashRepository]. */
class TrashRepositoryImpl(
    private val source: MediaSource,
    private val decisions: DecisionDao,
) : TrashRepository {

    /** Photos in the trash, most recently decided first. */
    override fun observeTrash(): Flow<List<TrashItem>> = decisions.observe(Decision.TRASH)
        .map { rows -> rows.map { TrashItem(it.mediaId, it.sizeBytes, it.decidedAt, it.mediaType) } }

    override fun observeTrashCount(): Flow<Int> = decisions.observeCount(Decision.TRASH)

    /** Total size of everything deleted for good so far. */
    override fun observeFreedBytes(): Flow<Long> = decisions.observeBytes(Decision.DELETED)

    /** Forgets the decision: the photo goes back to the review queue as not yet decided. */
    override suspend fun restore(ids: Collection<Long>) {
        for (chunk in ids.chunked(IDS_PER_QUERY)) decisions.deleteWhere(chunk, Decision.TRASH)
    }

    override suspend fun recordDeleted(ids: Collection<Long>): Set<Long> {
        val stillThere = source.existingIds(ids)
        val gone = ids.filter { it !in stillThere }
        for (chunk in gone.chunked(IDS_PER_QUERY)) decisions.move(chunk, Decision.TRASH, Decision.DELETED)
        return gone.toSet()
    }

    /**
     * Drops trash entries whose photo no longer exists (another app deleted it), so they do not
     * show up blank or end up in a delete request. Those photos were not freed by this app, so
     * nothing is added to "space freed".
     *
     * Only call this when the app can see the whole gallery. With partial access, photos the user
     * did not share look "missing" and their decisions would be thrown away.
     */
    override suspend fun pruneMissing() {
        val inTrash = decisions.observe(Decision.TRASH).first().map { it.mediaId }
        if (inTrash.isEmpty()) return
        val existing = source.existingIds(inTrash)
        restore(inTrash.filter { it !in existing })
    }
}

// Room expands `IN (:ids)` into one bound variable per id, and SQLite limits how many one statement may have.
private const val IDS_PER_QUERY = 500
