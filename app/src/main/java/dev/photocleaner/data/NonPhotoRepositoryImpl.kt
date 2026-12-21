// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import dev.photocleaner.data.db.NonPhotoDao
import dev.photocleaner.data.db.NonPhotoEntity
import dev.photocleaner.domain.model.Judgement
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.NonPhotoBatch
import dev.photocleaner.domain.model.NonPhotoResult
import dev.photocleaner.domain.repository.NonPhotoRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Reads the pictures a few at a time and remembers each verdict in Room.
 *
 * @param judge reads one picture, see [Judgement]; see [NonPhotoAnalyzer.analyze].
 */
class NonPhotoRepositoryImpl(
    private val dao: NonPhotoDao,
    private val judge: suspend (MediaItem) -> Judgement,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : NonPhotoRepository {

    override suspend fun cachedOf(items: List<MediaItem>): Map<Long, NonPhotoResult> =
        items.map { it.id }.chunked(IDS_PER_QUERY)
            .flatMap { dao.rowsOf(it) }
            .associate { it.mediaId to it.result() }

    override suspend fun analyze(items: List<MediaItem>): NonPhotoBatch {
        val saved = cachedOf(items)
        val missing = items.filter { it.id !in saved }
        if (missing.isEmpty()) return NonPhotoBatch(saved, postponed = 0)
        val gate = Semaphore(PARALLEL_READS)
        val judged = coroutineScope {
            missing.map { item -> async(io) { gate.withPermit { item.id to judge(item) } } }.awaitAll()
        }
        val fresh = HashMap<Long, NonPhotoResult>()
        var postponed = 0
        for ((id, judgement) in judged) {
            when (judgement) {
                is Judgement.Done -> fresh[id] = judgement.result
                Judgement.Unreadable -> fresh[id] = NonPhotoResult(0.0, null) // remembered as a photo, so it is not tried over and over
                Judgement.Postponed -> postponed++
            }
        }
        val now = clock()
        dao.upsertAll(fresh.map { (id, result) -> NonPhotoEntity.of(id, result, now) })
        return NonPhotoBatch(saved + fresh, postponed)
    }
}

private const val PARALLEL_READS = 3
private const val IDS_PER_QUERY = 500
