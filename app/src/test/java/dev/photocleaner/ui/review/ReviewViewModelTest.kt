package dev.photocleaner.ui.review

import dev.photocleaner.data.media.MediaSource
import dev.photocleaner.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelTest {

    private class FakeMediaSource(var items: List<MediaItem> = emptyList()) : MediaSource {
        var failWith: Exception? = null
        override suspend fun loadImages(): List<MediaItem> {
            failWith?.let { throw it }
            return items
        }
    }

    private fun photos(vararg ids: Long) = ids.map {
        MediaItem(id = it, dateTakenMillis = it * 1000, sizeBytes = 1024, mimeType = "image/jpeg", bucketName = "Camera")
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun ReviewViewModel.reviewing() = state.value as ReviewUiState.Reviewing

    @Test
    fun `starts on the first photo with the second queued as next`() {
        val vm = ReviewViewModel(FakeMediaSource(photos(1, 2, 3)))
        vm.load()

        val s = vm.reviewing()
        assertEquals(1L, s.current.id)
        assertEquals(listOf(2L, 3L), s.upcoming.map { it.id })
        assertEquals(1, s.position)
        assertEquals(3, s.total)
        assertEquals(0, s.kept)
        assertEquals(0, s.trashed)
    }

    @Test
    fun `keep and trash advance and update the counters`() {
        val vm = ReviewViewModel(FakeMediaSource(photos(1, 2, 3)))
        vm.load()

        vm.keep()
        vm.trash()

        val s = vm.reviewing()
        assertEquals(3L, s.current.id)
        assertTrue(s.upcoming.isEmpty())
        assertEquals(3, s.position)
        assertEquals(1, s.kept)
        assertEquals(1, s.trashed)
    }

    @Test
    fun `deciding the last photo finishes the review`() {
        val vm = ReviewViewModel(FakeMediaSource(photos(1, 2)))
        vm.load()

        vm.trash()
        vm.keep()

        assertEquals(ReviewUiState.Done(kept = 1, trashed = 1), vm.state.value)
    }

    @Test
    fun `empty gallery shows the empty state`() {
        val vm = ReviewViewModel(FakeMediaSource(emptyList()))
        vm.load()

        assertEquals(ReviewUiState.Empty, vm.state.value)
    }

    @Test
    fun `decisions after the end are ignored`() {
        val vm = ReviewViewModel(FakeMediaSource(photos(1)))
        vm.load()
        vm.keep()

        vm.trash()

        assertEquals(ReviewUiState.Done(kept = 1, trashed = 0), vm.state.value)
    }

    @Test
    fun `reload keeps earlier decisions and only queues new photos`() {
        val source = FakeMediaSource(photos(1, 2))
        val vm = ReviewViewModel(source)
        vm.load()
        vm.keep() // photo 1 decided

        source.items = photos(1, 2, 3) // user granted access to one more photo
        vm.load()

        val s = vm.reviewing()
        assertEquals(2L, s.current.id)
        assertEquals(listOf(3L), s.upcoming.map { it.id })
        assertEquals(2, s.position)
        assertEquals(3, s.total)
        assertEquals(1, s.kept)
    }

    @Test
    fun `upcoming holds at most three photos and shrinks near the end`() {
        val vm = ReviewViewModel(FakeMediaSource(photos(1, 2, 3, 4, 5, 6)))
        vm.load()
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
        val vm = ReviewViewModel(source)
        vm.load()

        assertTrue(vm.state.value is ReviewUiState.Error)
    }
}
