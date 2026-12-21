// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import dev.photocleaner.data.db.NonPhotoEntity
import dev.photocleaner.domain.model.Judgement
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
    private var postponing = emptySet<Long>()

    /** Picture n scores n / 10; ids 5 and up are text, the others photos. */
    private fun repository() = NonPhotoRepositoryImpl(
        dao = dao,
        judge = { item ->
            read += item.id
            when {
                item.id in postponing -> Judgement.Postponed
                item.id in unreadable -> Judgement.Unreadable
                item.id >= 5 -> Judgement.Done(NonPhotoResult(item.id / 10.0, NonPhotoKind.TEXT))
                else -> Judgement.Done(NonPhotoResult(item.id / 10.0, null))
            }
        },
        clock = { 123L },
        io = Dispatchers.Unconfined,
    )

    private fun pictures(vararg ids: Long) = ids.map { burstPhoto(it, it * 1000) }

    @Test
    fun `verdicts are worked out and remembered, a photo has no kind`() = runBlocking {
        val found = repository().analyze(pictures(1, 5)).results

        assertEquals(mapOf(1L to NonPhotoResult(0.1, null), 5L to NonPhotoResult(0.5, NonPhotoKind.TEXT)), found)
        assertEquals(NonPhotoEntity(5, 0.5, "TEXT", 123), dao.rows[5])
        assertNull(dao.rows[1]!!.kind)
    }

    @Test
    fun `what is remembered is not read again`() = runBlocking {
        repository().analyze(pictures(1, 5))
        read.clear()

        val found = repository().analyze(pictures(1, 5, 6)).results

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

        val found = repository().analyze(pictures(2)).results
        read.clear()
        repository().analyze(pictures(2))

        assertEquals(NonPhotoResult(0.0, null), found[2L])
        assertEquals(emptyList<Long>(), read)
    }

    @Test
    fun `a picture that could not be judged now is counted as postponed, not remembered, and tried again next time`() = runBlocking {
        postponing = setOf(6L)

        val first = repository().analyze(pictures(5, 6))
        assertEquals(setOf(5L), first.results.keys)
        assertEquals(1, first.postponed)
        assertNull(dao.rows[6])

        postponing = emptySet()
        val second = repository().analyze(pictures(5, 6))
        assertEquals(setOf(5L, 6L), second.results.keys)
        assertEquals(0, second.postponed)
    }

    @Test
    fun `ids are asked in blocks so SQLite is not overloaded`() = runBlocking {
        repository().cachedOf(pictures(*LongArray(1200) { it + 1L }))

        assertEquals(500, dao.largestIdListSeen)
    }
}
