// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.repository

import dev.photocleaner.domain.model.TrashItem
import kotlinx.coroutines.flow.Flow

/**
 * The photos the user marked for deletion, and what happens to them: restoring them to the review
 * queue, or recording that they were deleted for good.
 *
 * Nothing here deletes a file. The deletion itself is a system request the user confirms on
 * screen; afterwards [markDeleted] only records what the system actually removed.
 */
interface TrashRepository {

    /** Photos in the trash, most recently decided first. */
    fun observeTrash(): Flow<List<TrashItem>>

    fun observeTrashCount(): Flow<Int>

    /** Total size of everything deleted for good so far. */
    fun observeFreedBytes(): Flow<Long>

    /** Forgets the decision: the photo goes back to the review queue as not yet decided. */
    suspend fun restore(ids: Collection<Long>)

    /**
     * Records as deleted those of [ids] that are really gone from the gallery, and returns them. The
     * system dialog's answer is not trusted, only what the gallery shows. Only photos still in the
     * trash change; their size stays for "space freed".
     */
    suspend fun recordDeleted(ids: Collection<Long>): Set<Long>

    /**
     * Drops trash entries whose photo no longer exists (another app deleted it). Only call this when
     * the app can see the whole gallery: with partial access, photos the user did not share look
     * "missing" and their decisions would be thrown away.
     */
    suspend fun pruneMissing()
}
