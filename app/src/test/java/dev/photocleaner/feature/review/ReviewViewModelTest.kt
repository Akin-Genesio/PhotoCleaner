// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import dev.photocleaner.data.MediaRepositoryImpl
import dev.photocleaner.domain.repository.MediaRepository
import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.domain.model.Category
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.photo
import dev.photocleaner.testing.photos
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelTest {

    private val dao = FakeDecisionDao()
    private var now = 100L

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Builds a ViewModel the way the app does; call again with the same [dao] to simulate reopening the app. */
    private fun newViewModel(source: FakeMediaSource, filter: MediaFilter = MediaFilter.All) =
        ReviewViewModel(
            MediaRepositoryImpl(source, dao, clock = { now++ }, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined),
            filter,
            computation = Dispatchers.Unconfined,
        ).also { it.load() }

    private fun ReviewViewModel.reviewing() = state.value as ReviewUiState.Reviewing

    @Test
    fun `starts on the first photo with the next ones queued`() {
        val vm = newViewModel(FakeMediaSource(photos(1, 2, 3)))

        val s = vm.reviewing()
        assertEquals(1L, s.current.id)
        assertEquals(listOf(2L, 3L), s.upcoming.map { it.id })
        assertEquals(0, s.reviewed)
        assertEquals(3, s.total)
        assertEquals(0, s.kept)
        assertEquals(0, s.trashed)
        assertFalse(s.canUndo)
    }

    @Test
    fun `keep and trash advance and update the counters`() {
        val vm = newViewModel(FakeMediaSource(photos(1, 2, 3)))

        vm.keep()
        vm.trash()

        val s = vm.reviewing()
        assertEquals(3L, s.current.id)
        assertTrue(s.upcoming.isEmpty())
        assertEquals(2, s.reviewed)
        assertEquals(1, s.kept)
        assertEquals(1, s.trashed)
        assertTrue(s.canUndo)
    }

    @Test
    fun `every decision is saved with the photo's details`() {
        val vm = newViewModel(FakeMediaSource(photos(1, 2)))

        vm.keep()
        vm.trash()

        assertEquals(
            DecisionEntity(1, Decision.KEEP, sizeBytes = 100, dateTakenMillis = 1000, bucketName = "Camera", decidedAt = 100),
            dao.rows[1],
        )
        assertEquals(
            DecisionEntity(2, Decision.TRASH, sizeBytes = 200, dateTakenMillis = 2000, bucketName = "Camera", decidedAt = 101),
            dao.rows[2],
        )
    }

    @Test
    fun `deciding the last photo finishes the review`() {
        val vm = newViewModel(FakeMediaSource(photos(1, 2)))

        vm.trash()
        vm.keep()

        assertEquals(ReviewUiState.Done(kept = 1, trashed = 1, canUndo = true), vm.state.value)
    }

    @Test
    fun `empty gallery shows the empty state`() {
        val vm = newViewModel(FakeMediaSource(emptyList()))

        assertEquals(ReviewUiState.Empty, vm.state.value)
    }

    @Test
    fun `decisions after the end are ignored`() {
        val vm = newViewModel(FakeMediaSource(photos(1)))
        vm.keep()

        vm.trash()

        assertEquals(ReviewUiState.Done(kept = 1, trashed = 0, canUndo = true), vm.state.value)
        assertEquals(setOf(1L), dao.rows.keys)
    }

    @Test
    fun `reopening the app resumes after the last decided photo`() {
        val source = FakeMediaSource(photos(1, 2, 3, 4, 5))
        val first = newViewModel(source)
        first.keep()
        first.trash()
        first.keep()

        val reopened = newViewModel(source) // same database, brand new ViewModel

        val s = reopened.reviewing()
        assertEquals(4L, s.current.id)
        assertEquals(3, s.reviewed)
        assertEquals(5, s.total)
        assertEquals(2, s.kept)
        assertEquals(1, s.trashed)
        assertFalse("undo does not survive closing the app", s.canUndo)
    }

    @Test
    fun `a new photo shows up first after reopening`() {
        val source = FakeMediaSource(photos(3, 2, 1)) // newest first
        newViewModel(source).apply { keep(); keep() }

        source.items = photos(4, 3, 2, 1) // the user took a photo meanwhile
        val reopened = newViewModel(source)

        val s = reopened.reviewing()
        assertEquals(4L, s.current.id)
        assertEquals(1L, s.upcoming.single().id)
        assertEquals(2, s.reviewed)
        assertEquals(4, s.total)
    }

    @Test
    fun `reload keeps earlier decisions and only queues the rest`() {
        val source = FakeMediaSource(photos(1, 2))
        val vm = newViewModel(source)
        vm.keep() // photo 1 decided

        source.items = photos(1, 2, 3) // user granted access to one more photo
        vm.load()

        val s = vm.reviewing()
        assertEquals(2L, s.current.id)
        assertEquals(listOf(3L), s.upcoming.map { it.id })
        assertEquals(1, s.reviewed)
        assertEquals(3, s.total)
        assertEquals(1, s.kept)
    }

    @Test
    fun `undo brings back photos in reverse order and forgets their decisions`() {
        val vm = newViewModel(FakeMediaSource(photos(1, 2, 3)))
        vm.keep()
        vm.trash()

        vm.undo()
        assertEquals(2L, vm.reviewing().current.id)
        assertEquals(0, vm.reviewing().trashed)
        assertEquals(1, vm.reviewing().kept)
        assertTrue(vm.reviewing().canUndo)
        assertEquals(setOf(1L), dao.rows.keys)

        vm.undo()
        assertEquals(1L, vm.reviewing().current.id)
        assertEquals(0, vm.reviewing().kept)
        assertFalse(vm.reviewing().canUndo)
        assertTrue(dao.rows.isEmpty())
    }

    @Test
    fun `undo works from the finished screen`() {
        val vm = newViewModel(FakeMediaSource(photos(1, 2)))
        vm.keep()
        vm.keep()
        assertTrue(vm.state.value is ReviewUiState.Done)

        vm.undo()

        val s = vm.reviewing()
        assertEquals(2L, s.current.id)
        assertEquals(1, s.kept)
        assertEquals(setOf(1L), dao.rows.keys)
    }

    @Test
    fun `undo with nothing to undo does nothing`() {
        val vm = newViewModel(FakeMediaSource(photos(1, 2)))

        vm.undo()

        assertEquals(1L, vm.reviewing().current.id)
        assertEquals(0, vm.reviewing().reviewed)
    }

    @Test
    fun `keep then undo then trash leaves a single coherent row`() {
        val vm = newViewModel(FakeMediaSource(photos(1, 2)))

        vm.keep()
        vm.undo()
        vm.trash()

        assertEquals(Decision.TRASH, dao.rows.getValue(1).decision)
        assertEquals(1, dao.rows.size)
        assertEquals(0, vm.reviewing().kept)
        assertEquals(1, vm.reviewing().trashed)
    }

    @Test
    fun `a failed save is reported but does not stop later saves`() {
        val vm = newViewModel(FakeMediaSource(photos(1, 2, 3)))
        assertFalse(vm.saveFailed.value)

        dao.failNextWrites = 1
        vm.keep() // this save fails
        vm.trash() // this one must still go through

        assertTrue(vm.saveFailed.value)
        assertEquals(3L, vm.reviewing().current.id) // the screen kept working
        assertEquals(setOf(2L), dao.rows.keys)
    }

    @Test
    fun `reloading waits for saves still in flight`() {
        val source = FakeMediaSource(photos(1, 2, 3))
        val vm = newViewModel(source)
        val gate = CompletableDeferred<Unit>()
        dao.upsertGate = gate

        vm.keep() // the save of photo 1 is now stuck
        vm.load() // must not read the database before that save lands
        gate.complete(Unit)

        val s = vm.reviewing()
        assertEquals("photo 1 must not come back", 2L, s.current.id)
        assertEquals(1, s.reviewed)
    }

    @Test
    fun `upcoming holds at most three photos and shrinks near the end`() {
        val vm = newViewModel(FakeMediaSource(photos(1, 2, 3, 4, 5, 6)))
        assertEquals(listOf(2L, 3L, 4L), vm.reviewing().upcoming.map { it.id })

        repeat(3) { vm.keep() } // now on photo 4
        assertEquals(listOf(5L, 6L), vm.reviewing().upcoming.map { it.id })

        vm.keep()
        vm.keep() // now on photo 6, the last one
        assertTrue(vm.reviewing().upcoming.isEmpty())
    }

    @Test
    fun `a failing source shows the error state`() {
        val source = FakeMediaSource(photos(1)).apply { failWith = SecurityException("no permission") }
        val vm = newViewModel(source)

        assertTrue(vm.state.value is ReviewUiState.Error)
    }

    private val mixedGallery = listOf(
        photo(1, "DCIM/Camera/"),
        photo(2, "WhatsApp/Media/WhatsApp Images/"),
        photo(3, "DCIM/Camera/"),
        photo(4, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/"),
        photo(5, "DCIM/Camera/"),
    )

    @Test
    fun `only photos of the chosen category are queued`() {
        val vm = newViewModel(FakeMediaSource(mixedGallery), MediaFilter.InCategory(Category.Camera))

        val s = vm.reviewing()
        assertEquals(1L, s.current.id)
        assertEquals(listOf(3L, 5L), s.upcoming.map { it.id })
        assertEquals(3, s.total)
        assertEquals(0, s.reviewed)
    }

    @Test
    fun `progress and resuming are relative to the chosen filter`() {
        val source = FakeMediaSource(mixedGallery)
        val camera = MediaFilter.InCategory(Category.Camera)
        val inCamera = newViewModel(source, camera)
        inCamera.keep() // photo 1

        assertEquals(1, inCamera.reviewing().reviewed)
        assertEquals(3, inCamera.reviewing().total)

        // Reopening the same choice resumes after photo 1...
        val reopened = newViewModel(source, camera).reviewing()
        assertEquals(3L, reopened.current.id)
        assertEquals(1, reopened.reviewed)

        // ...and "all photos" counts that decision too, starting from the first photo still undecided.
        val all = newViewModel(source, MediaFilter.All).reviewing()
        assertEquals(2L, all.current.id)
        assertEquals(1, all.reviewed)
        assertEquals(5, all.total)
    }

    @Test
    fun `a photo decided in one choice does not come back in another`() {
        val source = FakeMediaSource(mixedGallery)
        newViewModel(source, MediaFilter.InCategory(Category.WhatsApp)).apply { keep(); trash() }

        val camera = newViewModel(source, MediaFilter.InCategory(Category.Camera)).reviewing()
        val all = newViewModel(source, MediaFilter.All).reviewing()

        assertEquals(3, camera.total) // untouched by the WhatsApp decisions
        assertEquals(1L, all.current.id)
        assertEquals(listOf(3L, 5L), all.upcoming.map { it.id }) // 2 and 4 are gone
    }
}
