// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the real Room database in memory on the JVM, so the queries are exercised without a device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DecisionDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: DecisionDao

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.decisionDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun row(id: Long, decision: Decision) = DecisionEntity(
        mediaId = id,
        decision = decision,
        sizeBytes = id * 10,
        dateTakenMillis = id * 1000,
        bucketName = "Album $id",
        decidedAt = 5000 + id,
    )

    @Test
    fun `upsert replaces the row with the same mediaId`() = runBlocking {
        dao.upsert(row(1, Decision.KEEP))
        dao.upsert(row(1, Decision.TRASH))

        assertEquals(listOf(1L), dao.decidedIds())
        assertEquals(0, dao.count(Decision.KEEP))
        assertEquals(1, dao.count(Decision.TRASH))
    }

    @Test
    fun `delete removes only that photo`() = runBlocking {
        dao.upsert(row(1, Decision.KEEP))
        dao.upsert(row(2, Decision.TRASH))

        dao.delete(1)

        assertEquals(listOf(2L), dao.decidedIds())
    }

    @Test
    fun `deleting a photo that was never decided is harmless`() = runBlocking {
        dao.delete(42)

        assertTrue(dao.decidedIds().isEmpty())
    }

    @Test
    fun `count is per decision`() = runBlocking {
        dao.upsert(row(1, Decision.KEEP))
        dao.upsert(row(2, Decision.KEEP))
        dao.upsert(row(3, Decision.TRASH))

        assertEquals(2, dao.count(Decision.KEEP))
        assertEquals(1, dao.count(Decision.TRASH))
    }

    @Test
    fun `decidedIds lists every decided photo`() = runBlocking {
        dao.upsert(row(3, Decision.KEEP))
        dao.upsert(row(1, Decision.TRASH))

        assertEquals(setOf(1L, 3L), dao.decidedIds().toSet())
    }

    @Test
    fun `observe returns only the asked decision, most recently decided first`() = runBlocking {
        dao.upsert(row(1, Decision.TRASH).copy(decidedAt = 100))
        dao.upsert(row(2, Decision.KEEP).copy(decidedAt = 500))
        dao.upsert(row(3, Decision.TRASH).copy(decidedAt = 300))
        dao.upsert(row(4, Decision.DELETED).copy(decidedAt = 900))

        val trash = dao.observe(Decision.TRASH).first()

        assertEquals(listOf(3L, 1L), trash.map { it.mediaId })
    }

    @Test
    fun `observe breaks ties with the newest photo first`() = runBlocking {
        dao.upsert(row(1, Decision.TRASH).copy(decidedAt = 100))
        dao.upsert(row(7, Decision.TRASH).copy(decidedAt = 100))
        dao.upsert(row(4, Decision.TRASH).copy(decidedAt = 100))

        assertEquals(listOf(7L, 4L, 1L), dao.observe(Decision.TRASH).first().map { it.mediaId })
    }

    @Test
    fun `move only changes rows that are at the starting decision`() = runBlocking {
        dao.upsert(row(1, Decision.TRASH))
        dao.upsert(row(2, Decision.KEEP))
        dao.upsert(row(3, Decision.TRASH))

        dao.move(listOf(1, 2), from = Decision.TRASH, to = Decision.DELETED)

        assertEquals(listOf(3L), dao.observe(Decision.TRASH).first().map { it.mediaId })
        assertEquals(listOf(1L), dao.observe(Decision.DELETED).first().map { it.mediaId })
        assertEquals(listOf(2L), dao.observe(Decision.KEEP).first().map { it.mediaId }) // not in TRASH, so untouched
    }

    @Test
    fun `deleteWhere only forgets rows holding that decision`() = runBlocking {
        dao.upsert(row(1, Decision.TRASH))
        dao.upsert(row(2, Decision.KEEP))
        dao.upsert(row(3, Decision.DELETED))

        dao.deleteWhere(listOf(1, 2, 3), Decision.TRASH)

        assertEquals(setOf(2L, 3L), dao.decidedIds().toSet())
    }

    @Test
    fun `bytes add up per decision and are zero when there are none`() = runBlocking {
        assertEquals(0L, dao.observeBytes(Decision.DELETED).first())

        dao.upsert(row(1, Decision.DELETED)) // 10 bytes
        dao.upsert(row(2, Decision.DELETED)) // 20 bytes
        dao.upsert(row(3, Decision.TRASH)) // 30 bytes, not counted

        assertEquals(30L, dao.observeBytes(Decision.DELETED).first())
        assertEquals(30L, dao.observeBytes(Decision.TRASH).first())
    }

    @Test
    fun `the observed count follows the data`() = runBlocking {
        assertEquals(0, dao.observeCount(Decision.TRASH).first())

        dao.upsert(row(1, Decision.TRASH))
        dao.upsert(row(2, Decision.TRASH))
        assertEquals(2, dao.observeCount(Decision.TRASH).first())

        dao.deleteWhere(listOf(1), Decision.TRASH)
        assertEquals(1, dao.observeCount(Decision.TRASH).first())
    }

    @Test
    fun `all fields survive a round trip`() = runBlocking {
        // The DAO has no read-all query yet (the trash screen adds one in Phase 5), so read through a raw query.
        dao.upsert(row(7, Decision.TRASH))

        val cursor = db.openHelper.readableDatabase.query(
            "SELECT mediaId, decision, sizeBytes, dateTakenMillis, bucketName, decidedAt FROM media_decision",
        )
        cursor.use {
            assertTrue(it.moveToFirst())
            assertEquals(7L, it.getLong(0))
            assertEquals("TRASH", it.getString(1))
            assertEquals(70L, it.getLong(2))
            assertEquals(7000L, it.getLong(3))
            assertEquals("Album 7", it.getString(4))
            assertEquals(5007L, it.getLong(5))
        }
    }

    @Test
    fun `the media type survives a round trip, and photos are the default`() = runBlocking {
        dao.upsert(row(1, Decision.TRASH).copy(mediaType = MediaType.VIDEO))
        dao.upsert(row(2, Decision.TRASH))

        val trash = dao.observe(Decision.TRASH).first().associateBy { it.mediaId }

        assertEquals(MediaType.VIDEO, trash.getValue(1).mediaType)
        assertEquals(MediaType.IMAGE, trash.getValue(2).mediaType)
    }

    @Test
    fun `observeDecisions lists id and decision of every row and follows changes`() = runBlocking {
        assertTrue(dao.observeDecisions().first().isEmpty())

        dao.upsert(row(1, Decision.KEEP))
        dao.upsert(row(2, Decision.TRASH))

        assertEquals(
            setOf(DecisionRef(1, Decision.KEEP), DecisionRef(2, Decision.TRASH)),
            dao.observeDecisions().first().toSet(),
        )
    }

    @Test
    fun `decisionsOf returns only the asked rows`() = runBlocking {
        dao.upsert(row(1, Decision.KEEP))
        dao.upsert(row(2, Decision.TRASH))
        dao.upsert(row(3, Decision.KEEP))

        assertEquals(
            setOf(DecisionRef(1, Decision.KEEP), DecisionRef(3, Decision.KEEP)),
            dao.decisionsOf(listOf(1, 3, 99)).toSet(),
        )
    }

    @Test
    fun `upsertAll inserts and replaces in one go, deleteAll removes only the listed rows`() = runBlocking {
        dao.upsert(row(1, Decision.KEEP))

        dao.upsertAll(listOf(row(1, Decision.TRASH), row(2, Decision.KEEP), row(3, Decision.KEEP)))
        assertEquals(1, dao.count(Decision.TRASH))
        assertEquals(setOf(1L, 2L, 3L), dao.decidedIds().toSet())

        dao.deleteAll(listOf(1, 3))
        assertEquals(listOf(2L), dao.decidedIds())
    }
}
