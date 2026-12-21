// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import dev.photocleaner.data.db.DecisionDao
import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.domain.model.AlbumRecord
import dev.photocleaner.domain.model.AlbumSummary
import dev.photocleaner.domain.model.SortOrder
import dev.photocleaner.domain.model.albumsOf
import dev.photocleaner.domain.model.inOrder
import dev.photocleaner.domain.model.membersOf
import dev.photocleaner.domain.repository.AlbumRepository
import dev.photocleaner.domain.repository.FavoriteRepository
import dev.photocleaner.domain.repository.NoAlbumRepository
import dev.photocleaner.domain.repository.NoFavorites
import dev.photocleaner.domain.repository.MediaQueue
import dev.photocleaner.domain.repository.MediaRepository
import dev.photocleaner.domain.repository.MediaSource
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.PreviousDecision
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneId
import dev.photocleaner.domain.model.GalleryStats
import dev.photocleaner.domain.model.computeGalleryStats
import dev.photocleaner.domain.model.PerceptualHash
import dev.photocleaner.domain.model.generalCandidates
import dev.photocleaner.domain.model.generalSimilarStat
import dev.photocleaner.domain.model.findSimilarGroups
import dev.photocleaner.domain.model.stat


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
 * @param cachedHashes only reads what was analysed before: the home screen must never start a long analysis.
 */
class MediaRepositoryImpl(
    private val source: MediaSource,
    private val decisions: DecisionDao,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
    /** The hashes already worked out for these photos (see [PhotoAnalysisRepository.cachedHashesOf]); none by default. */
    private val cachedHashes: suspend (List<MediaItem>) -> Map<Long, PerceptualHash> = { emptyMap() },
    private val favorites: FavoriteRepository = NoFavorites,
    private val albums: AlbumRepository = NoAlbumRepository,
    /** The order of the queue and of the grid; the source always hands out newest first. */
    private val sortOrder: () -> SortOrder = { SortOrder.NewestFirst },
) : MediaRepository {

    /** The ids in the album the filter names, or none for any other filter. */
    private suspend fun membersOf(filter: MediaFilter): Set<Long> =
        if (filter is MediaFilter.InAlbum) filter.membersOf(emptySet(), currentAlbums()).orEmpty() else emptySet()

    /** The albums as the app has them right now; read on every load so a change made elsewhere shows. */
    private suspend fun currentAlbums(): List<AlbumRecord> {
        albums.refresh()
        return albums.albums.value
    }

    /** The favourites as the system has them right now; read on every load, since other apps can change them. */
    private suspend fun currentFavorites(): Set<Long> {
        favorites.refresh()
        return favorites.favorites.value
    }


    override suspend fun loadQueue(filter: MediaFilter): MediaQueue {
        val zone = zone()
        val items = source.loadMedia()
        val marked = currentFavorites()
        val members = membersOf(filter)
        val decided = decisions.decidedIds()
        val kept = decisions.count(Decision.KEEP)
        val trashed = decisions.count(Decision.TRASH)
        return withContext(computation) {
            val inFilter = items.filter { filter.matches(it, zone, marked, members) }
            val decidedSet = decided.toHashSet()
            MediaQueue(
                pending = inFilter.filter { it.id !in decidedSet }.inOrder(sortOrder()),
                total = inFilter.size,
                kept = kept,
                trashed = trashed,
                reviewed = decidedSet.size,
            )
        }
    }

    /** Totals and "still to review" for the home screen buttons and the month list. */
    override suspend fun loadStats(): GalleryStats {
        val zone = zone()
        val items = source.loadMedia()
        val decided = decisions.allDecisions().associate { it.mediaId to it.decision }
        val marked = currentFavorites()
        val records = currentAlbums()
        // Only what was analysed before is read: the home must never start the long analysis.
        val hashes = cachedHashes(generalCandidates(items, decided))
        return withContext(computation) {
            computeGalleryStats(items, decided.keys, zone, marked).copy(
                albums = albumsOf(items, decided, records),
                similarCamera = findSimilarGroups(items, decided).stat(),
                similarGeneral = generalSimilarStat(items, decided, hashes),
                kept = items.count { decided[it.id] == Decision.KEEP },
                reviewed = decided.size,
            )
        }
    }

    override suspend fun loadAlbums(): List<AlbumSummary> {
        val decided = decisions.allDecisions().associate { it.mediaId to it.decision }
        return albumsOf(source.loadMedia(), decided, currentAlbums())
    }

    private fun entityOf(item: MediaItem, decision: Decision) = DecisionEntity(
        mediaId = item.id,
        decision = decision,
        sizeBytes = item.sizeBytes,
        dateTakenMillis = item.dateTakenMillis,
        bucketName = item.bucketName,
        decidedAt = clock(),
        mediaType = item.type,
    )

    override suspend fun loadAll(filter: MediaFilter): List<MediaItem> {
        val zone = zone()
        val items = source.loadMedia()
        val marked = currentFavorites()
        val members = membersOf(filter)
        return withContext(computation) { items.filter { filter.matches(it, zone, marked, members) }.inOrder(sortOrder()) }
    }

    override fun observeDecisions(): Flow<Map<Long, Decision>> =
        decisions.observeDecisions().map { rows -> rows.associate { it.mediaId to it.decision } }

    override suspend fun decideAll(items: List<MediaItem>, decision: Decision, within: MediaFilter): List<PreviousDecision> {
        val before = HashMap<Long, Decision>()
        for (chunk in items.chunked(IDS_PER_QUERY)) {
            decisions.decisionsOf(chunk.map { it.id }).forEach { before[it.mediaId] = it.decision }
        }
        decisions.upsertAll(items.map { entityOf(it, decision) })
        if (decision == Decision.TRASH && within is MediaFilter.InAlbum) albums.remove(within.name, items)
        return items.map { PreviousDecision(it, before[it.id]) }
    }

    override suspend fun restoreDecisions(previous: List<PreviousDecision>, within: MediaFilter) {
        val (undecided, decided) = previous.partition { it.decision == null }
        for (chunk in undecided.chunked(IDS_PER_QUERY)) decisions.deleteAll(chunk.map { it.item.id })
        decisions.upsertAll(decided.map { entityOf(it.item, it.decision!!) })
        if (within is MediaFilter.InAlbum) albums.add(within.name, previous.map { it.item })
    }
}

// Room expands `IN (:ids)` into one bound variable per id, and SQLite limits how many one statement may have.
private const val IDS_PER_QUERY = 500
