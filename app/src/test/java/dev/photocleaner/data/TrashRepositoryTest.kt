// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import dev.photocleaner.domain.model.TrashItem
import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaType
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.photos
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TrashRepositoryTest {

    private val dao = FakeDecisionDao()
    private val source = FakeMediaSource(photos(1, 2, 3, 4))
    private val repository = TrashRepositoryImpl(source, dao)

    private fun row(id: Long, decision: Decision, size: Long = id * 100, decidedAt: Long = id) =
        DecisionEntity(id, decision, sizeBytes = size, dateTakenMillis = 0, bucketName = null, decidedAt = decidedAt)

    private fun goneFromGallery(vararg ids: Long) {
        source.items = source.items.filter { it.id !in ids.toSet() }
    }

    private fun put(vararg rows: DecisionEntity) = runBlocking { rows.forEach { dao.upsert(it) } }

    @Test
    fun `the trash lists only trashed photos, most recently decided first`() = runBlocking {
        put(row(1, Decision.TRASH, decidedAt = 10), row(2, Decision.KEEP), row(3, Decision.TRASH, decidedAt = 30))

        val trash = repository.observeTrash().first()

        assertEquals(listOf(3L, 1L), trash.map { it.mediaId })
        assertEquals(TrashItem(mediaId = 3, sizeBytes = 300, decidedAt = 30), trash.first())
    }

    @Test
    fun `restoring forgets the decision, so the photo returns to the review queue`() = runBlocking {
        put(row(1, Decision.TRASH))

        repository.restore(listOf(1))

        assertTrue(dao.rows.isEmpty())
        assertTrue(dao.decidedIds().isEmpty()) // what the review queue reads: photo 1 is undecided again
    }

    @Test
    fun `restoring only touches photos that are in the trash`() = runBlocking {
        put(row(1, Decision.TRASH), row(2, Decision.KEEP), row(3, Decision.DELETED))

        repository.restore(listOf(1, 2, 3))

        assertEquals(setOf(2L, 3L), dao.rows.keys)
        assertEquals(Decision.KEEP, dao.rows.getValue(2).decision)
    }

    @Test
    fun `deleted photos leave the trash and their size counts as freed`() = runBlocking {
        put(row(1, Decision.TRASH, size = 100), row(2, Decision.TRASH, size = 250))
        goneFromGallery(1) // what the system does when the user allows the request

        repository.recordDeleted(listOf(1))

        assertEquals(listOf(2L), repository.observeTrash().first().map { it.mediaId })
        assertEquals(100L, repository.observeFreedBytes().first())
        assertEquals(1, repository.observeTrashCount().first())
    }

    @Test
    fun `recording a deletion never touches photos outside the trash`() = runBlocking {
        put(row(1, Decision.KEEP, size = 100))
        goneFromGallery(1)

        repository.recordDeleted(listOf(1))

        assertEquals(Decision.KEEP, dao.rows.getValue(1).decision)
        assertEquals(0L, repository.observeFreedBytes().first())
    }

    @Test
    fun `pruning drops trash entries whose photo is gone and leaves the rest alone`() = runBlocking {
        source.items = photos(1, 2) // photo 3 was deleted by another app
        put(row(1, Decision.TRASH), row(2, Decision.TRASH), row(3, Decision.TRASH), row(4, Decision.DELETED, size = 400))

        repository.pruneMissing()

        assertEquals(setOf(1L, 2L, 4L), dao.rows.keys)
        assertEquals(400L, repository.observeFreedBytes().first()) // freed space is not recomputed
    }

    @Test
    fun `pruning leaves everything if the gallery cannot be read`() {
        put(row(1, Decision.TRASH), row(2, Decision.TRASH))
        source.existingIdsFailure = SecurityException("no access")

        assertThrows(SecurityException::class.java) { runBlocking { repository.pruneMissing() } }

        assertEquals(setOf(1L, 2L), dao.rows.keys)
    }

    @Test
    fun `big batches are sent to the database in blocks of at most 500 ids`() = runBlocking {
        val ids = (1L..1200L).toList()
        ids.forEach { put(row(it, Decision.TRASH)) }

        source.items = emptyList() // all of them left the gallery
        repository.recordDeleted(ids)
        assertTrue(dao.rows.values.all { it.decision == Decision.DELETED })
        assertTrue("largest block was ${dao.largestIdListSeen}", dao.largestIdListSeen <= 500)

        repository.restore(ids) // nothing is in the trash any more, but it must still work in blocks
        assertTrue(dao.largestIdListSeen <= 500)
    }

    @Test
    fun `the trash reports whether each item is a photo or a video`() = runBlocking {
        put(row(1, Decision.TRASH).copy(mediaType = MediaType.VIDEO), row(2, Decision.TRASH))

        val trash = repository.observeTrash().first()

        assertEquals(MediaType.IMAGE, trash.single { it.mediaId == 2L }.type)
        assertEquals(MediaType.VIDEO, trash.single { it.mediaId == 1L }.type)
    }

    @Test
    fun `only photos really gone from the gallery are recorded as deleted, and returned`() = runBlocking {
        put(row(1, Decision.TRASH, size = 100), row(2, Decision.TRASH, size = 250))
        goneFromGallery(1) // the user allowed the dialog, but photo 2 is still there

        val recorded = repository.recordDeleted(listOf(1, 2))

        assertEquals(setOf(1L), recorded)
        assertEquals(Decision.DELETED, dao.rows.getValue(1).decision)
        assertEquals(Decision.TRASH, dao.rows.getValue(2).decision)
        assertEquals(100L, repository.observeFreedBytes().first())
    }

    @Test
    fun `if the gallery cannot be read nothing is recorded`() {
        put(row(1, Decision.TRASH))
        source.existingIdsFailure = SecurityException("no access")

        assertThrows(SecurityException::class.java) { runBlocking { repository.recordDeleted(listOf(1)) } }

        assertEquals(Decision.TRASH, dao.rows.getValue(1).decision)
    }
}
