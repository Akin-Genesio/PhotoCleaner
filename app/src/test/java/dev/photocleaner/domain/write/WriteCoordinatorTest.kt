package dev.photocleaner.domain.write

import dev.photocleaner.domain.model.MediaType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WriteCoordinatorTest {

    private val applied = mutableListOf<Long>()

    /** Ids the gallery shows as unchanged after the system accepted. */
    private var untouched = emptySet<Long>()

    private fun items(vararg ids: Long) = ids.map { WriteItem(it, MediaType.IMAGE, sizeBytes = it * 10) }

    private fun coordinator(batchSize: Int = 1000) = WriteCoordinator(
        batchSize = batchSize,
        verify = { batch -> batch.filter { it.id !in untouched } },
        apply = { applied += it.map { item -> item.id } },
    )

    private fun ids(c: WriteCoordinator) = c.progress.value.current?.map { it.id }

    @Test
    fun `nothing to write starts nothing`() {
        val c = coordinator()
        c.start(emptyList())
        assertFalse(c.active)
    }

    @Test
    fun `a large set is split into requests of at most the batch size`() {
        val c = coordinator(batchSize = 2)
        c.start(items(1, 2, 3, 4, 5))

        assertEquals(3, c.progress.value.batches.size)
        assertEquals(listOf(1L, 2L), ids(c))
    }

    @Test
    fun `a second start is ignored while a write is under way`() {
        val c = coordinator()
        c.start(items(1))
        c.start(items(2, 3))

        assertEquals(listOf(1L), ids(c))
    }

    @Test
    fun `the request in flight marker survives until the answer`() {
        val c = coordinator()
        c.start(items(1))
        assertFalse(c.progress.value.inFlight)
        c.onRequestLaunched()
        assertTrue(c.progress.value.inFlight)
    }

    @Test
    fun `allowed requests go through one by one and add up`() = runBlocking {
        val c = coordinator(batchSize = 2)
        c.start(items(1, 2, 3))

        assertNull(c.onResult(true))
        assertEquals(listOf(3L), ids(c))
        assertFalse(c.progress.value.inFlight)

        val outcome = c.onResult(true)
        assertEquals(WriteOutcome.Done(applied = 3, bytes = 60), outcome)
        assertEquals(listOf(1L, 2L, 3L), applied)
        assertFalse(c.active)
    }

    @Test
    fun `only what the gallery confirms is applied, the rest is reported as remaining`() = runBlocking {
        untouched = setOf(2L)
        val c = coordinator()
        c.start(items(1, 2, 3))

        val outcome = c.onResult(true)

        assertEquals(WriteOutcome.Partly(applied = 2, remaining = 1, bytes = 40), outcome)
        assertEquals(listOf(1L, 3L), applied)
    }

    @Test
    fun `declining stops the sequence and keeps what earlier requests already did`() = runBlocking {
        val c = coordinator(batchSize = 1)
        c.start(items(1, 2, 3))
        c.onResult(true)

        val outcome = c.onResult(false)

        assertEquals(WriteOutcome.Declined(applied = 1, bytes = 10), outcome)
        assertEquals(listOf(1L), applied)
        assertFalse(c.active)
    }

    @Test
    fun `declining the first request changes nothing`() = runBlocking {
        val c = coordinator()
        c.start(items(1, 2))

        assertEquals(WriteOutcome.Declined(applied = 0, bytes = 0), c.onResult(false))
        assertTrue(applied.isEmpty())
    }

    @Test
    fun `an answer with no request pending is ignored`() = runBlocking {
        assertNull(coordinator().onResult(true))
    }
}
