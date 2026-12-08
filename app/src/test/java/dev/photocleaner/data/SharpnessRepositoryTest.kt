package dev.photocleaner.data

import dev.photocleaner.data.db.PhotoScoreEntity
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.testing.FakePhotoScoreDao
import dev.photocleaner.testing.burstPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SharpnessRepositoryTest {

    private val dao = FakePhotoScoreDao()
    private val decoded = mutableListOf<Long>()

    /** Every photo scores its id times ten, except the ids in [unreadable], which cannot be decoded. */
    private var unreadable = emptySet<Long>()

    private fun repository() = SharpnessRepositoryImpl(
        dao = dao,
        thumbnailScore = { item: MediaItem ->
            decoded += item.id
            if (item.id in unreadable) null else item.id * 10.0
        },
        clock = { 123L },
        io = Dispatchers.Unconfined,
    )

    private fun photos(vararg ids: Long) = ids.map { burstPhoto(it, it * 1000) }

    @Test
    fun `scores are worked out and remembered`() = runBlocking {
        val scores = repository().scoresOf(photos(1, 2))

        assertEquals(mapOf(1L to 10.0, 2L to 20.0), scores)
        assertEquals(PhotoScoreEntity(1, 10.0, 123), dao.rows[1])
    }

    @Test
    fun `a remembered score is not worked out again, only what is missing is`() = runBlocking {
        dao.rows[1] = PhotoScoreEntity(1, 99.0, 1)

        val scores = repository().scoresOf(photos(1, 2))

        assertEquals(mapOf(1L to 99.0, 2L to 20.0), scores) // the saved value wins
        assertEquals(listOf(2L), decoded) // photo 1 was not decoded
    }

    @Test
    fun `a photo that cannot be read has no score and is not saved`() = runBlocking {
        unreadable = setOf(2L)

        val scores = repository().scoresOf(photos(1, 2))

        assertEquals(mapOf(1L to 10.0), scores)
        assertTrue(2L !in dao.rows)
    }

    @Test
    fun `a second call finds everything saved and decodes nothing`() = runBlocking {
        val repository = repository()
        repository.scoresOf(photos(1, 2, 3))
        decoded.clear()

        repository.scoresOf(photos(1, 2, 3))

        assertTrue(decoded.isEmpty())
    }

    @Test
    fun `no photos, no work`() = runBlocking {
        assertTrue(repository().scoresOf(emptyList()).isEmpty())
        assertTrue(decoded.isEmpty())
    }

    @Test
    fun `lookups go to the database in blocks of at most 500 ids`() = runBlocking {
        repository().scoresOf(photos(*(1L..1200L).toList().toLongArray()))

        assertTrue("largest block was ${dao.largestIdListSeen}", dao.largestIdListSeen <= 500)
    }
}
