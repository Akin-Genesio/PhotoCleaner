package dev.photocleaner.feature.nonphoto

import dev.photocleaner.data.MediaRepositoryImpl
import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.NonPhotoKind
import dev.photocleaner.domain.model.NonPhotoResult
import dev.photocleaner.domain.repository.NonPhotoRepository
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.burstPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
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

/** What the detector says, by picture id; [cached] are the ones remembered, [unreadable] cannot be judged now. */
private class FakeNonPhotos(
    private val verdicts: Map<Long, NonPhotoResult>,
    cached: Set<Long> = emptySet(),
    private val unreadable: Set<Long> = emptySet(),
) : NonPhotoRepository {
    private val remembered = verdicts.filterKeys { it in cached }.toMutableMap()
    val blocks = mutableListOf<List<Long>>()

    override suspend fun cachedOf(items: List<MediaItem>) = items.mapNotNull { i -> remembered[i.id]?.let { i.id to it } }.toMap()

    override suspend fun analyze(items: List<MediaItem>): Map<Long, NonPhotoResult> {
        blocks += items.map { it.id }
        items.filter { it.id !in unreadable }.forEach { remembered[it.id] = verdicts[it.id] ?: NonPhotoResult(0.0, null) }
        return items.mapNotNull { i -> remembered[i.id]?.let { i.id to it } }.toMap()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class NonPhotoViewModelTest {

    private val dao = FakeDecisionDao()

    // 1 and 2 are photos; 3 is a screenshot, 4 text, 5 a graphic, 6 text.
    private val gallery = (1L..6L).map { burstPhoto(it, takenMillis = it * 1000) }
    private val verdicts = mapOf(
        1L to NonPhotoResult(0.1, null),
        2L to NonPhotoResult(0.2, null),
        3L to NonPhotoResult(0.95, NonPhotoKind.SCREENSHOT),
        4L to NonPhotoResult(0.8, NonPhotoKind.TEXT),
        5L to NonPhotoResult(0.5, NonPhotoKind.GRAPHIC),
        6L to NonPhotoResult(0.6, NonPhotoKind.TEXT),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(nonPhotos: NonPhotoRepository = FakeNonPhotos(verdicts, cached = verdicts.keys)) = NonPhotoViewModel(
        repository = MediaRepositoryImpl(FakeMediaSource(gallery), dao, clock = { 50L }, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined),
        nonPhotos = nonPhotos,
    )

    private fun decided(id: Long, decision: Decision) = runBlocking {
        dao.upsert(DecisionEntity(id, decision, sizeBytes = 0, dateTakenMillis = 0, bucketName = null, decidedAt = 1))
    }

    private fun NonPhotoViewModel.shown() = state.value.visible.map { it.item.id }

    @Test
    fun `lists what is not a photo, the most drawn first, and leaves the photos out`() {
        val vm = viewModel()

        assertEquals(NonPhotoPhase.Ready, vm.state.value.phase)
        assertEquals(listOf(3L, 4L, 6L, 5L), vm.shown())
    }

    @Test
    fun `a picture already decided is not looked at`() {
        decided(4, Decision.KEEP)

        assertEquals(listOf(3L, 6L, 5L), viewModel().shown())
    }

    @Test
    fun `the filter narrows the list to one kind and the chips count each kind`() {
        val vm = viewModel()

        vm.setFilter(NonPhotoKind.TEXT)

        assertEquals(listOf(4L, 6L), vm.shown())
        assertEquals(mapOf(NonPhotoKind.SCREENSHOT to 1, NonPhotoKind.TEXT to 2, NonPhotoKind.GRAPHIC to 1), vm.state.value.counts)
    }

    @Test
    fun `nothing is ticked by default, select all ticks what is shown and again unticks it`() {
        val vm = viewModel()
        assertTrue(vm.state.value.selected.isEmpty())

        vm.setFilter(NonPhotoKind.TEXT)
        vm.toggleAll()
        assertEquals(setOf(4L, 6L), vm.state.value.selected)
        assertTrue(vm.state.value.allSelected)

        vm.toggleAll()
        assertTrue(vm.state.value.selected.isEmpty())
    }

    @Test
    fun `a ticked picture that a filter hides is not counted as selected`() {
        val vm = viewModel()
        vm.toggle(3)

        vm.setFilter(NonPhotoKind.TEXT)

        assertTrue(vm.state.value.selected.isEmpty())
    }

    @Test
    fun `excluding sends the ticked pictures to the trash and they leave the list`() {
        val vm = viewModel()
        vm.toggle(3)
        vm.toggle(5)

        vm.excludeSelected()

        assertEquals(listOf(4L, 6L), vm.shown())
        assertEquals(NonPhotoMessage.Trashed(2), vm.state.value.message)
        assertEquals(Decision.TRASH, vm.state.value.decisions[3])
    }

    @Test
    fun `undo restores the pictures`() {
        val vm = viewModel()
        vm.toggle(3)
        vm.excludeSelected()

        vm.undoLast()

        assertTrue(3L in vm.shown())
        assertEquals(null, vm.state.value.message)
    }

    @Test
    fun `when something is not remembered the screen waits for the user before reading anything`() {
        val analysis = FakeNonPhotos(verdicts, cached = setOf(1L, 2L))
        val vm = viewModel(analysis)

        assertEquals(NonPhotoPhase.Analyzing(done = 2, total = 6, started = false), vm.state.value.phase)
        assertTrue(analysis.blocks.isEmpty())
    }

    @Test
    fun `after the go-ahead the pictures are read and the list shown`() {
        val analysis = FakeNonPhotos(verdicts, cached = setOf(1L, 2L))
        val vm = viewModel(analysis)

        vm.startAnalysis()

        assertEquals(NonPhotoPhase.Ready, vm.state.value.phase)
        assertEquals(listOf(listOf(3L, 4L, 5L, 6L)), analysis.blocks)
        assertEquals(listOf(3L, 4L, 6L, 5L), vm.shown())
        assertFalse(vm.state.value.incomplete)
    }

    @Test
    fun `pictures that could not be judged now are skipped and the screen says so`() {
        val analysis = FakeNonPhotos(verdicts, cached = setOf(1L, 2L), unreadable = setOf(4L))
        val vm = viewModel(analysis)

        vm.startAnalysis()

        assertEquals(listOf(3L, 6L, 5L), vm.shown())
        assertTrue(vm.state.value.incomplete)
    }
}
