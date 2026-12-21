// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.trash

import dev.photocleaner.data.TrashRepositoryImpl
import dev.photocleaner.domain.repository.TrashRepository
import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaType
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.photos
import dev.photocleaner.testing.video
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TrashViewModelTest {

    private val dao = FakeDecisionDao()
    private val source = FakeMediaSource()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Puts photos in the trash and in the gallery. A higher id was decided later, so it comes first. */
    private fun trash(vararg ids: Long) {
        source.items = source.items + photos(*ids)
        runBlocking {
            ids.forEach { dao.upsert(DecisionEntity(it, Decision.TRASH, sizeBytes = it * 100, dateTakenMillis = 0, bucketName = null, decidedAt = it)) }
        }
    }

    /** Puts a video in the trash and in the gallery. */
    private fun trashVideo(id: Long, decidedAt: Long = id) {
        source.items = source.items + video(id)
        runBlocking {
            dao.upsert(
                DecisionEntity(id, Decision.TRASH, sizeBytes = id * 100, dateTakenMillis = 0, bucketName = null, decidedAt = decidedAt, mediaType = MediaType.VIDEO),
            )
        }
    }

    private fun viewModel(canPrune: Boolean = false, batchSize: Int = MAX_DELETE_BATCH) =
        TrashViewModel(TrashRepositoryImpl(source, dao), canPrune, batchSize)

    /** What the system does when the user allows the request: the photos leave the gallery. */
    private fun systemDeletes(vararg ids: Long) {
        source.items = source.items.filter { it.id !in ids.toSet() }
    }

    private fun TrashViewModel.ids() = state.value.items.map { it.mediaId }

    private fun TrashViewModel.pendingIds() = writeCoordinator.progress.value.current?.map { it.id }

    private fun decisionOf(id: Long) = dao.rows[id]?.decision

    @Test
    fun `shows the trashed photos, most recent first, with their total size`() {
        trash(1, 2, 3)

        val vm = viewModel()

        assertFalse(vm.state.value.loading)
        assertEquals(listOf(3L, 2L, 1L), vm.ids())
        assertEquals(600L, vm.state.value.totalBytes)
    }

    @Test
    fun `selection toggles, selects everything and clears`() {
        trash(1, 2, 3)
        val vm = viewModel()

        vm.toggle(2)
        assertEquals(setOf(2L), vm.state.value.selected)
        vm.toggle(2)
        assertTrue(vm.state.value.selected.isEmpty())

        vm.selectAll()
        assertEquals(setOf(1L, 2L, 3L), vm.state.value.selected)
        vm.clearSelection()
        assertTrue(vm.state.value.selected.isEmpty())
    }

    @Test
    fun `a photo that leaves the trash is no longer selected`() {
        trash(1, 2)
        val vm = viewModel()
        vm.selectAll()

        runBlocking { dao.deleteWhere(listOf(1), Decision.TRASH) }

        assertEquals(setOf(2L), vm.state.value.selected)
    }

    @Test
    fun `restoring the selection brings back only those photos`() {
        trash(1, 2, 3)
        val vm = viewModel()
        vm.toggle(2)

        vm.restore()

        assertEquals(listOf(3L, 1L), vm.ids())
        assertNull(decisionOf(2)) // undecided again: back in the review queue
        assertEquals(TrashMessage.Restored(1), vm.state.value.message)
    }

    @Test
    fun `restoring with nothing selected brings back everything`() {
        trash(1, 2, 3)
        val vm = viewModel()

        vm.restore()

        assertTrue(vm.ids().isEmpty())
        assertTrue(dao.rows.isEmpty())
        assertEquals(TrashMessage.Restored(3), vm.state.value.message)
    }

    @Test
    fun `deleting offers the first batch to the system, in trash order`() {
        trash(1, 2, 3, 4, 5)
        val vm = viewModel(batchSize = 2)

        vm.delete()

        val s = vm.state.value
        assertEquals(listOf(5L, 4L), vm.pendingIds())
        assertEquals(1, s.batch)
        assertEquals(3, s.batchCount) // 2 + 2 + 1
        assertFalse(vm.writeCoordinator.progress.value.inFlight)
        assertTrue(s.deleting)
        assertEquals(setOf(1L, 2L, 3L, 4L, 5L), dao.rows.keys) // nothing is touched until the system answers
        assertTrue(dao.rows.values.all { it.decision == Decision.TRASH })
    }

    @Test
    fun `deleting only targets the selection when there is one`() {
        trash(1, 2, 3)
        val vm = viewModel()
        vm.toggle(2)

        vm.delete()

        assertEquals(listOf(2L), vm.pendingIds())
    }

    @Test
    fun `deleting an empty trash does nothing`() {
        val vm = viewModel()

        vm.delete()

        assertNull(vm.pendingIds())
    }

    @Test
    fun `refusing the dialog changes nothing`() {
        trash(1, 2, 3)
        val vm = viewModel()
        vm.delete()

        vm.onDeleteResult(allowed = false)

        assertNull(vm.pendingIds())
        assertEquals(TrashMessage.NotDeleted, vm.state.value.message)
        assertTrue(dao.rows.values.all { it.decision == Decision.TRASH })
        assertEquals(0L, vm.state.value.freedBytes)
    }

    @Test
    fun `allowed and gone, the photos are recorded as deleted and the space counts as freed`() {
        trash(1, 2)
        val vm = viewModel()
        vm.delete()

        systemDeletes(1, 2)
        vm.onDeleteResult(allowed = true)

        assertTrue(vm.ids().isEmpty())
        assertEquals(Decision.DELETED, decisionOf(1))
        assertEquals(Decision.DELETED, decisionOf(2))
        assertEquals(300L, vm.state.value.freedBytes)
        assertEquals(TrashMessage.Deleted(count = 2, bytes = 300), vm.state.value.message)
        assertNull(vm.pendingIds())
    }

    @Test
    fun `a trash bigger than one batch is deleted in sequence, one dialog each`() {
        trash(1, 2, 3, 4, 5)
        val vm = viewModel(batchSize = 2)
        vm.delete()

        assertEquals(listOf(5L, 4L), vm.pendingIds())
        systemDeletes(5, 4)
        vm.onDeleteResult(allowed = true)

        assertEquals(listOf(3L, 2L), vm.pendingIds()) // the next dialog, not a message yet
        assertEquals(2, vm.state.value.batch)
        assertNull(vm.state.value.message)
        systemDeletes(3, 2)
        vm.onDeleteResult(allowed = true)

        assertEquals(listOf(1L), vm.pendingIds())
        systemDeletes(1)
        vm.onDeleteResult(allowed = true)

        assertNull(vm.pendingIds())
        assertEquals(TrashMessage.Deleted(count = 5, bytes = 1500), vm.state.value.message)
        assertEquals(1500L, vm.state.value.freedBytes)
    }

    @Test
    fun `refusing a later batch stops the sequence but keeps what was already deleted`() {
        trash(1, 2, 3, 4)
        val vm = viewModel(batchSize = 2)
        vm.delete()
        systemDeletes(4, 3)
        vm.onDeleteResult(allowed = true)

        vm.onDeleteResult(allowed = false) // the second dialog

        assertEquals(TrashMessage.Deleted(count = 2, bytes = 700), vm.state.value.message)
        assertEquals(Decision.DELETED, decisionOf(4))
        assertEquals(Decision.TRASH, decisionOf(2))
        assertEquals(Decision.TRASH, decisionOf(1))
        assertEquals(listOf(2L, 1L), vm.ids())
    }

    @Test
    fun `only photos that really disappeared are recorded as deleted`() {
        trash(1, 2, 3)
        val vm = viewModel()
        vm.delete()

        systemDeletes(3, 2) // photo 1 is still in the gallery
        vm.onDeleteResult(allowed = true)

        assertEquals(Decision.DELETED, decisionOf(3))
        assertEquals(Decision.DELETED, decisionOf(2))
        assertEquals(Decision.TRASH, decisionOf(1))
        assertEquals(listOf(1L), vm.ids())
        assertEquals(TrashMessage.PartlyDeleted(deleted = 2, remaining = 1, bytes = 500), vm.state.value.message)
        assertEquals(500L, vm.state.value.freedBytes)
    }

    @Test
    fun `a second delete is ignored while one is under way, and the open dialog is remembered`() {
        trash(1, 2)
        val vm = viewModel()
        vm.delete()

        val offered = vm.writeCoordinator.takeRequest()
        assertTrue(vm.writeCoordinator.progress.value.inFlight)

        vm.delete() // e.g. a double tap, or the screen was recreated and the button is pressed again

        assertEquals(offered?.map { it.id }, vm.pendingIds())
        assertTrue(vm.writeCoordinator.progress.value.inFlight)
        assertNull(vm.writeCoordinator.takeRequest()) // and no second dialog is handed out
    }

    @Test
    fun `failing to build the system request ends the deletion with an error and keeps the photos`() {
        trash(1, 2)
        val vm = viewModel()
        vm.delete()

        vm.onDeleteRequestFailed()

        assertNull(vm.pendingIds())
        assertEquals(TrashMessage.Error, vm.state.value.message)
        assertTrue(dao.rows.values.all { it.decision == Decision.TRASH })
    }

    @Test
    fun `a failure while recording the result ends with an error`() {
        trash(1)
        val vm = viewModel()
        vm.delete()
        source.existingIdsFailure = SecurityException("no access")

        vm.onDeleteResult(allowed = true)

        assertEquals(TrashMessage.Error, vm.state.value.message)
        assertNull(vm.pendingIds())
    }

    @Test
    fun `a message is shown once`() {
        trash(1)
        val vm = viewModel()
        vm.restore()

        vm.messageShown()

        assertNull(vm.state.value.message)
    }

    @Test
    fun `photos another app deleted are dropped from the trash when the app sees the whole gallery`() {
        trash(1, 2, 3)
        systemDeletes(2)

        val vm = viewModel(canPrune = true)

        assertEquals(listOf(3L, 1L), vm.ids())
    }

    @Test
    fun `with partial access the trash is never pruned`() {
        trash(1, 2, 3)
        systemDeletes(2) // looks missing, but the user may simply not have shared it

        val vm = viewModel(canPrune = false)

        assertEquals(listOf(3L, 2L, 1L), vm.ids())
    }

    @Test
    fun `a gallery that cannot be read does not break the screen or lose anything`() {
        trash(1, 2)
        source.existingIdsFailure = SecurityException("no access")

        val vm = viewModel(canPrune = true)

        assertEquals(listOf(2L, 1L), vm.ids())
    }

    @Test
    fun `the trash keeps the type of each item, photos and videos side by side`() {
        trash(1)
        trashVideo(2)

        val vm = viewModel()

        assertEquals(listOf(MediaType.VIDEO, MediaType.IMAGE), vm.state.value.items.map { it.type })
    }

    @Test
    fun `a mixed selection goes to the system in one request, each item with its type`() {
        trash(1, 3)
        trashVideo(2)
        val vm = viewModel()

        vm.delete()

        val pending = vm.writeCoordinator.progress.value.current!!
        assertEquals(listOf(3L, 2L, 1L), pending.map { it.id })
        assertEquals(listOf(MediaType.IMAGE, MediaType.VIDEO, MediaType.IMAGE), pending.map { it.type })
        assertEquals(1, vm.state.value.batchCount)
    }

    @Test
    fun `deleted videos are recorded as deleted too, and their size counts as freed`() {
        trashVideo(1)
        trashVideo(2)
        val vm = viewModel()
        vm.delete()

        systemDeletes(1, 2)
        vm.onDeleteResult(allowed = true)

        assertEquals(Decision.DELETED, decisionOf(1))
        assertEquals(MediaType.VIDEO, dao.rows.getValue(1).mediaType) // the type stays on the row
        assertEquals(300L, vm.state.value.freedBytes)
        assertEquals(TrashMessage.Deleted(count = 2, bytes = 300), vm.state.value.message)
    }

    @Test
    fun `a video that outlives the request stays in the trash`() {
        trash(1)
        trashVideo(2)
        val vm = viewModel()
        vm.delete()

        systemDeletes(1) // the video is still there
        vm.onDeleteResult(allowed = true)

        assertEquals(Decision.TRASH, decisionOf(2))
        assertEquals(TrashMessage.PartlyDeleted(deleted = 1, remaining = 1, bytes = 100), vm.state.value.message)
    }
}
