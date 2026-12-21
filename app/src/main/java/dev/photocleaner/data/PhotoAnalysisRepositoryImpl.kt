// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import android.content.ContentResolver
import android.util.Size
import dev.photocleaner.data.db.PhotoHashDao
import dev.photocleaner.data.db.PhotoHashEntity
import dev.photocleaner.data.db.PhotoScoreDao
import dev.photocleaner.data.db.PhotoScoreEntity
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.MediaType
import dev.photocleaner.domain.model.PerceptualHash
import dev.photocleaner.domain.model.PhotoAnalysis
import dev.photocleaner.domain.model.analyzeLuma
import dev.photocleaner.domain.repository.PhotoAnalysisRepository
import dev.photocleaner.platform.mediaUri
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Analyses photos by decoding the gallery's own small thumbnail of each (cheap, and at that size sharpness
 * ranks the shots of one burst the same way and the hash tells copies apart), a few at a time. One decode
 * gives the sharpness and the hash, and both are remembered in Room.
 */
class PhotoAnalysisRepositoryImpl(
    private val scores: PhotoScoreDao,
    private val hashes: PhotoHashDao,
    /** Decodes one photo and analyses it; null when it cannot be read. See [analyzeThumbnail]. */
    private val analyze: (MediaItem) -> PhotoAnalysis?,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : PhotoAnalysisRepository {

    override suspend fun scoresOf(items: List<MediaItem>): Map<Long, Double> {
        val saved = items.map { it.id }.chunked(IDS_PER_QUERY)
            .flatMap { scores.scoresOf(it) }
            .associate { it.mediaId to it.sharpness }
        val missing = items.filter { it.id !in saved }
        if (missing.isEmpty()) return saved
        return saved + analyzeAndSave(missing).mapValues { it.value.sharpness }
    }

    override suspend fun hashesOf(items: List<MediaItem>): Map<Long, PerceptualHash> {
        val saved = cachedHashesOf(items)
        val missing = items.filter { it.id !in saved }
        if (missing.isEmpty()) return saved
        val fresh = analyzeAndSave(missing)
        return saved + missing.associate { it.id to (fresh[it.id]?.hash ?: PerceptualHash.ZERO) }
    }

    override suspend fun cachedHashesOf(items: List<MediaItem>): Map<Long, PerceptualHash> =
        items.map { it.id }.chunked(IDS_PER_QUERY)
            .flatMap { hashes.hashesOf(it) }
            .associate { it.mediaId to it.hash() }

    /** Decodes [missing], remembers what was learned and returns the analyses of the photos that could be read. */
    private suspend fun analyzeAndSave(missing: List<MediaItem>): Map<Long, PhotoAnalysis> {
        val gate = Semaphore(PARALLEL_DECODES)
        val fresh = coroutineScope {
            missing.map { item -> async(io) { gate.withPermit { analyze(item)?.let { item.id to it } } } }.awaitAll()
        }.filterNotNull().toMap()

        val now = clock()
        if (fresh.isNotEmpty()) scores.upsertAll(fresh.map { (id, a) -> PhotoScoreEntity(id, a.sharpness, now) })
        // A photo that cannot be read is remembered with the empty hash, so it is not tried over and over.
        hashes.upsertAll(missing.map { PhotoHashEntity.of(it.id, fresh[it.id]?.hash ?: PerceptualHash.ZERO, now) })
        return fresh
    }
}

/** The analysis of [item], from the gallery's own thumbnail of it; null when it cannot be decoded. */
fun analyzeThumbnail(resolver: ContentResolver, item: MediaItem): PhotoAnalysis? = try {
    val bitmap = resolver.loadThumbnail(mediaUri(MediaType.IMAGE, item.id), Size(THUMBNAIL_PX, THUMBNAIL_PX), null)
    val width = bitmap.width
    val height = bitmap.height
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    bitmap.recycle()
    analyzeLuma(IntArray(pixels.size) { luma(pixels[it]) }, width, height)
} catch (e: Exception) {
    null // a photo that cannot be read simply has no analysis
}

private fun luma(argb: Int): Int =
    (((argb shr 16) and 0xFF) * 299 + ((argb shr 8) and 0xFF) * 587 + (argb and 0xFF) * 114) / 1000

private const val THUMBNAIL_PX = 256
private const val PARALLEL_DECODES = 2
private const val IDS_PER_QUERY = 500
