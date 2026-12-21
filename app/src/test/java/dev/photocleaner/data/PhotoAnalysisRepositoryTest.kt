// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import dev.photocleaner.data.db.PhotoHashEntity
import dev.photocleaner.data.db.PhotoScoreEntity
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.PerceptualHash
import dev.photocleaner.domain.model.PhotoAnalysis
import dev.photocleaner.testing.FakePhotoHashDao
import dev.photocleaner.testing.FakePhotoScoreDao
import dev.photocleaner.testing.burstPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoAnalysisRepositoryTest {

    private val scoreDao = FakePhotoScoreDao()
    private val hashDao = FakePhotoHashDao()
    private val decoded = mutableListOf<Long>()

    /** Photo n scores n * 10 and hashes to (n, 0, 0, 0), except the ids in [unreadable], which cannot be decoded. */
    private var unreadable = emptySet<Long>()

    private fun hashOf(id: Long) = PerceptualHash(id, 0, 0, 0)

    private fun repository() = PhotoAnalysisRepositoryImpl(
        scores = scoreDao,
        hashes = hashDao,
        analyze = { item: MediaItem ->
            decoded += item.id
            if (item.id in unreadable) null else PhotoAnalysis(item.id * 10.0, hashOf(item.id))
        },
        clock = { 123L },
        io = Dispatchers.Unconfined,
    )

    private fun photos(vararg ids: Long) = ids.map { burstPhoto(it, it * 1000) }

    @Test
    fun `scores are worked out and remembered, and so are the hashes from the same decode`() = runBlocking {
        val scores = repository().scoresOf(photos(1, 2))

        assertEquals(mapOf(1L to 10.0, 2L to 20.0), scores)
        assertEquals(PhotoScoreEntity(1, 10.0, 123), scoreDao.rows[1])
        assertEquals(PhotoHashEntity.of(1, hashOf(1), 123), hashDao.rows[1])
        assertEquals(listOf(1L, 2L), decoded) // one decode each, not one per measure
    }

    @Test
    fun `hashes are worked out and remembered, with the sharpness from the same decode`() = runBlocking {
        val hashes = repository().hashesOf(photos(1, 2))

        assertEquals(mapOf(1L to hashOf(1), 2L to hashOf(2)), hashes)
        assertEquals(PhotoHashEntity.of(2, hashOf(2), 123), hashDao.rows[2])
        assertEquals(PhotoScoreEntity(2, 20.0, 123), scoreDao.rows[2])
        assertEquals(listOf(1L, 2L), decoded)
    }

    @Test
    fun `a remembered score is not worked out again, only what is missing is`() = runBlocking {
        scoreDao.rows[1] = PhotoScoreEntity(1, 99.0, 1)

        val scores = repository().scoresOf(photos(1, 2))

        assertEquals(mapOf(1L to 99.0, 2L to 20.0), scores) // the saved value wins
        assertEquals(listOf(2L), decoded) // photo 1 was not decoded
    }

    @Test
    fun `a photo scored before but never hashed is decoded once for its hash`() = runBlocking {
        scoreDao.rows[1] = PhotoScoreEntity(1, 99.0, 1)

        val hashes = repository().hashesOf(photos(1))

        assertEquals(mapOf(1L to hashOf(1)), hashes)
        assertEquals(listOf(1L), decoded)
    }

    @Test
    fun `a remembered hash is not worked out again`() = runBlocking {
        hashDao.rows[1] = PhotoHashEntity.of(1, PerceptualHash(7, 7, 7, 7), 1)

        val hashes = repository().hashesOf(photos(1, 2))

        assertEquals(PerceptualHash(7, 7, 7, 7), hashes[1L]) // the saved value wins
        assertEquals(listOf(2L), decoded)
    }

    @Test
    fun `a photo that cannot be read has no score, the empty hash, and is not tried again for its hash`() = runBlocking {
        unreadable = setOf(2L)
        val repository = repository()

        val scores = repository.scoresOf(photos(1, 2))
        assertEquals(mapOf(1L to 10.0), scores)
        assertTrue(2L !in scoreDao.rows)

        decoded.clear()
        val hashes = repository.hashesOf(photos(1, 2))

        assertEquals(PerceptualHash.ZERO, hashes[2L])
        assertTrue(decoded.isEmpty()) // the empty hash is remembered like any other
    }

    @Test
    fun `reading the remembered hashes decodes nothing and leaves out what was never analysed`() = runBlocking {
        hashDao.rows[1] = PhotoHashEntity.of(1, hashOf(1), 1)

        val cached = repository().cachedHashesOf(photos(1, 2))

        assertEquals(mapOf(1L to hashOf(1)), cached)
        assertTrue(decoded.isEmpty())
    }

    @Test
    fun `a second call finds everything saved and decodes nothing`() = runBlocking {
        val repository = repository()
        repository.scoresOf(photos(1, 2, 3))
        repository.hashesOf(photos(1, 2, 3))
        decoded.clear()

        repository.scoresOf(photos(1, 2, 3))
        repository.hashesOf(photos(1, 2, 3))

        assertTrue(decoded.isEmpty())
    }

    @Test
    fun `no photos, no work`() = runBlocking {
        assertTrue(repository().scoresOf(emptyList()).isEmpty())
        assertTrue(repository().hashesOf(emptyList()).isEmpty())
        assertTrue(decoded.isEmpty())
    }

    @Test
    fun `lookups go to the database in blocks of at most 500 ids`() = runBlocking {
        val many = photos(*(1L..1200L).toList().toLongArray())
        repository().scoresOf(many)
        repository().cachedHashesOf(many)

        assertTrue("largest score block was ${scoreDao.largestIdListSeen}", scoreDao.largestIdListSeen <= 500)
        assertTrue("largest hash block was ${hashDao.largestIdListSeen}", hashDao.largestIdListSeen <= 500)
    }
}
