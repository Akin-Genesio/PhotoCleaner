// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.repository

import dev.photocleaner.domain.model.AlbumSummary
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
 * @property reviewed every decision recorded (kept, trashed or deleted for good), over all sessions and filters: how many
 *   items the user has reviewed in all.
 */
data class MediaQueue(
    val pending: List<MediaItem>,
    val total: Int,
    val kept: Int,
    val trashed: Int,
    val reviewed: Int = kept + trashed,
)

/** The gallery joined with the saved decisions. */
interface MediaRepository {

    suspend fun loadQueue(filter: MediaFilter = MediaFilter.All): MediaQueue

    /** Totals and "still to review" for the home screen buttons and the month list. */
    suspend fun loadStats(): GalleryStats

    /** The albums with their covers and counts, as the home lists them: what the album sheet offers to add to. */
    suspend fun loadAlbums(): List<AlbumSummary>

    /** Every item the filter matches, decided or not, newest first: what the gallery grid shows. */
    suspend fun loadAll(filter: MediaFilter): List<MediaItem>

    /** The decision of every decided item, kept up to date. Items without a decision are absent. */
    fun observeDecisions(): Flow<Map<Long, Decision>>

    /**
     * Gives all [items] the same [decision] in one go, and returns what each had before so it can be undone.
     * [within] is the choice the user decides in: sending items to the trash from an album also takes them out of
     * that album, and [restoreDecisions] with the same [within] puts them back.
     */
    suspend fun decideAll(items: List<MediaItem>, decision: Decision, within: MediaFilter = MediaFilter.All): List<PreviousDecision>

    /** Puts every item back to the decision it had before [decideAll] (and back in the album it left, see [within] there). */
    suspend fun restoreDecisions(previous: List<PreviousDecision>, within: MediaFilter = MediaFilter.All)
}
