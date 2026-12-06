package dev.photocleaner.data.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.photocleaner.model.Decision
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
}
