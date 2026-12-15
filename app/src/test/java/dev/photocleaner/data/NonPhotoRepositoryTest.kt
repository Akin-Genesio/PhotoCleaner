package dev.photocleaner.data

import dev.photocleaner.data.db.NonPhotoEntity
import dev.photocleaner.domain.model.NonPhotoKind
import dev.photocleaner.domain.model.NonPhotoResult
import dev.photocleaner.testing.FakeNonPhotoDao
import dev.photocleaner.testing.burstPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NonPhotoRepositoryTest {

    private val dao = FakeNonPhotoDao()
    private val read = mutableListOf<Long>()
    private var unreadable = emptySet<Long>()
    private var failing = emptySet<Long>()

    /** Picture n scores n / 10; ids 5 and up are text, the others photos. */
    private fun repository() = NonPhotoRepositoryImpl(
        dao = dao,
        analyze = { item ->
            read += item.id
            when {
                item.id in failing -> error("text reading unavailable")
                item.id in unreadable -> null
                item.id >= 5 -> NonPhotoResult(item.id / 10.0, NonPhotoKind.TEXT)
                else -> NonPhotoResult(item.id / 10.0, null)
            }
        },
        clock = { 123L },
        io = Dispatchers.Unconfined,
    )

    private fun pictures(vararg ids: Long) = ids.map { burstPhoto(it, it * 1000) }

    @Test
    fun `verdicts are worked out and remembered, a photo has no kind`() = runBlocking {
        val found = repository().analyze(pictures(1, 5))

        assertEquals(mapOf(1L to NonPhotoResult(0.1, null), 5L to NonPhotoResult(0.5, NonPhotoKind.TEXT)), found)
        assertEquals(NonPhotoEntity(5, 0.5, "TEXT", 123), dao.rows[5])
        assertNull(dao.rows[1]!!.kind)
    }

    @Test
    fun `what is remembered is not read again`() = runBlocking {
        repository().analyze(pictures(1, 5))
        read.clear()

        val found = repository().analyze(pictures(1, 5, 6))

        assertEquals(listOf(6L), read)
        assertEquals(setOf(1L, 5L, 6L), found.keys)
    }

    @Test
    fun `cachedOf answers from the table without reading anything`() = runBlocking {
        repository().analyze(pictures(5))
        read.clear()

        assertEquals(mapOf(5L to NonPhotoResult(0.5, NonPhotoKind.TEXT)), repository().cachedOf(pictures(5, 6)))
        assertEquals(emptyList<Long>(), read)
    }

    @Test
    fun `a picture that cannot be decoded is remembered as a photo so it is not tried again`() = runBlocking {
        unreadable = setOf(2L)

        val found = repository().analyze(pictures(2))
        read.clear()
        repository().analyze(pictures(2))

        assertEquals(NonPhotoResult(0.0, null), found[2L])
        assertEquals(emptyList<Long>(), read)
    }

    @Test
    fun `a picture that could not be judged now is left out and tried again next time`() = runBlocking {
        failing = setOf(6L)

        val first = repository().analyze(pictures(5, 6))
        assertEquals(setOf(5L), first.keys)
        assertNull(dao.rows[6])

        failing = emptySet()
        val second = repository().analyze(pictures(5, 6))
        assertEquals(setOf(5L, 6L), second.keys)
    }

    @Test
    fun `ids are asked in blocks so SQLite is not overloaded`() = runBlocking {
        repository().cachedOf(pictures(*LongArray(1200) { it + 1L }))

        assertEquals(500, dao.largestIdListSeen)
    }
}
