package dev.photocleaner.data

import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.model.Decision
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.photos
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaRepositoryTest {

    private val dao = FakeDecisionDao()

    private fun decision(id: Long, decision: Decision) = DecisionEntity(id, decision, 0, 0, null, 0)

    @Test
    fun `decisions about photos no longer in the gallery do not affect the queue or the total`() = runBlocking {
        dao.upsert(decision(2, Decision.KEEP))
        dao.upsert(decision(99, Decision.TRASH)) // deleted by another app
        val repository = MediaRepository(FakeMediaSource(photos(1, 2, 3)), dao)

        val queue = repository.loadQueue()

        assertEquals(listOf(1L, 3L), queue.pending.map { it.id })
        assertEquals(3, queue.total)
    }

    @Test
    fun `counters add up every recorded decision`() = runBlocking {
        dao.upsert(decision(1, Decision.KEEP))
        dao.upsert(decision(2, Decision.KEEP))
        dao.upsert(decision(99, Decision.TRASH))
        val repository = MediaRepository(FakeMediaSource(photos(1, 2, 3)), dao)

        val queue = repository.loadQueue()

        assertEquals(2, queue.kept)
        assertEquals(1, queue.trashed)
    }

    @Test
    fun `decide stores the photo's details and undo removes them`() = runBlocking {
        val repository = MediaRepository(FakeMediaSource(), dao, clock = { 777L })
        val photo = photos(5).single()

        repository.decide(photo, Decision.TRASH)
        assertEquals(DecisionEntity(5, Decision.TRASH, 500, 5000, "Camera", 777), dao.rows[5])

        repository.undo(photo)
        assertNull(dao.rows[5])
    }
}
