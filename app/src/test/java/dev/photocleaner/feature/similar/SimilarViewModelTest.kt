package dev.photocleaner.feature.similar

import dev.photocleaner.data.MediaRepositoryImpl
import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.repository.SharpnessRepository
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.burstPhoto
import kotlinx.coroutines.CompletableDeferred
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
import java.time.ZoneOffset

/** Sharpness the test decides; [gate] holds the analysis back until the test lets it go. */
private class FakeSharpness(
    private val scores: Map<Long, Double>,
    val gate: CompletableDeferred<Unit>? = null,
    private val fail: Boolean = false,
) : SharpnessRepository {
    override suspend fun scoresOf(items: List<MediaItem>): Map<Long, Double> {
        gate?.await()
        if (fail) error("cannot read the pictures")
        val wanted = items.map { it.id }.toSet()
        return scores.filterKeys { it in wanted }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SimilarViewModelTest {

    private val dao = FakeDecisionDao()

    // Newest burst: 11 and 10, 4 s apart. Older burst: 1, 2, 3, 4 s apart. Photo 20 is alone.
    private val gallery = listOf(
        burstPhoto(11, takenMillis = 1_000_000 + 4_000),
        burstPhoto(10, takenMillis = 1_000_000),
        burstPhoto(20, takenMillis = 500_000),
        burstPhoto(3, takenMillis = 8_000),
        burstPhoto(2, takenMillis = 4_000),
        burstPhoto(1, takenMillis = 0),
    )

    // In the older burst photo 1 is sharp; in the newer one photo 10 is.
    private val scores = mapOf(1L to 100.0, 2L to 10.0, 3L to 10.0, 10L to 80.0, 11L to 5.0)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(sharpness: SharpnessRepository = FakeSharpness(scores)) = SimilarViewModel(
        repository = MediaRepositoryImpl(FakeMediaSource(gallery), dao, clock = { 50L }, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined),
        sharpness = sharpness,
        zone = { ZoneOffset.UTC },
        computation = Dispatchers.Unconfined,
    )

    private fun decided(id: Long, decision: Decision) = runBlocking {
        dao.upsert(DecisionEntity(id, decision, sizeBytes = 0, dateTakenMillis = 0, bucketName = null, decidedAt = 1))
    }

    private fun SimilarViewModel.groupIds() = state.value.groups.map { g -> g.items.map { it.id } }

    @Test
    fun `lists the bursts newest first and leaves out a photo that is alone`() {
        val vm = viewModel()

        assertEquals(listOf(listOf(10L, 11L), listOf(1L, 2L, 3L)), vm.groupIds())
        assertEquals(2, vm.state.value.totalGroups)
    }

    private fun SimilarViewModel.groupKey(index: Int) = state.value.groups[index].key

    @Test
    fun `nothing is ticked by default, even once the scores have arrived and the best is marked`() {
        val vm = viewModel()

        assertTrue(vm.state.value.selected.isEmpty())
        assertEquals(mapOf(vm.groupKey(0) to 10L, vm.groupKey(1) to 1L), vm.state.value.best)
        assertFalse(vm.state.value.analyzing)
    }

    @Test
    fun `selecting a burst ticks every photo but the best, and again unticks them`() {
        val vm = viewModel()

        vm.toggleGroup(vm.groupKey(1))
        assertEquals(setOf(2L, 3L), vm.state.value.selected)

        vm.toggleGroup(vm.groupKey(1))
        assertTrue(vm.state.value.selected.isEmpty())
    }

    @Test
    fun `selecting a burst finishes the job when some of its photos are ticked already`() {
        val vm = viewModel()
        vm.toggle(2)

        vm.toggleGroup(vm.groupKey(1))

        assertEquals(setOf(2L, 3L), vm.state.value.selected)
    }

    @Test
    fun `selecting a burst does nothing until it has been analysed`() {
        val gate = CompletableDeferred<Unit>()
        val vm = viewModel(FakeSharpness(scores, gate))

        vm.toggleGroup(vm.groupKey(1))
        assertTrue(vm.state.value.selected.isEmpty())
        assertTrue(vm.state.value.analyzing)
        assertEquals(0, vm.state.value.analyzed)

        gate.complete(Unit)
        assertEquals(2, vm.state.value.analyzed)
        vm.toggleGroup(vm.groupKey(1))

        assertEquals(setOf(2L, 3L), vm.state.value.selected)
    }

    @Test
    fun `selecting a burst never ticks a photo the user already kept, which stays in the burst`() {
        decided(3, Decision.KEEP)
        val vm = viewModel()

        vm.toggleGroup(vm.groupKey(1))

        assertEquals(listOf(1L, 2L, 3L), vm.groupIds()[1])
        assertEquals(setOf(2L), vm.state.value.selected)
        assertEquals(Decision.KEEP, vm.state.value.decisions[3L])
    }

    @Test
    fun `excluding the selected photos trashes them, and a burst left with one photo disappears`() {
        val vm = viewModel()
        vm.toggleGroup(vm.groupKey(0))
        vm.toggleGroup(vm.groupKey(1))

        vm.excludeSelected()

        assertEquals(setOf(2L, 3L, 11L), dao.rows.keys)
        assertTrue(dao.rows.values.all { it.decision == Decision.TRASH })
        assertTrue(vm.state.value.groups.isEmpty())
        assertEquals(SimilarMessage.Trashed(3), vm.state.value.message)
    }

    @Test
    fun `excluding one burst leaves the others alone`() {
        val vm = viewModel()
        vm.toggleGroup(vm.groupKey(0))
        vm.toggleGroup(vm.groupKey(1))

        vm.excludeGroup(vm.groupKey(1))

        assertEquals(setOf(2L, 3L), dao.rows.keys)
        assertEquals(listOf(listOf(10L, 11L)), vm.groupIds())
        assertEquals(setOf(11L), vm.state.value.selected)
    }

    @Test
    fun `a ticked photo that was kept goes to the trash too, and undo gives back the keep`() {
        decided(3, Decision.KEEP)
        val vm = viewModel()
        vm.toggle(3)

        vm.excludeGroup(vm.groupKey(1))
        assertEquals(Decision.TRASH, dao.rows[3L]?.decision)

        vm.undoLast()

        assertEquals(Decision.KEEP, dao.rows[3L]?.decision)
        assertNull(dao.rows[2L])
        assertEquals(listOf(1L, 2L, 3L), vm.groupIds()[1])
    }

    @Test
    fun `undo brings the excluded photos back to their burst`() {
        val vm = viewModel()
        vm.toggleGroup(vm.groupKey(0))
        vm.toggleGroup(vm.groupKey(1))
        vm.excludeSelected()

        vm.undoLast()

        assertTrue(dao.rows.isEmpty())
        assertEquals(listOf(listOf(10L, 11L), listOf(1L, 2L, 3L)), vm.groupIds())
    }

    @Test
    fun `nothing ticked means excluding does nothing`() {
        val vm = viewModel()

        vm.excludeSelected()

        assertTrue(dao.rows.isEmpty())
        assertNull(vm.state.value.message)
    }

    @Test
    fun `when the analysis fails the bursts stay, there is no best, and the user is told`() {
        val vm = viewModel(FakeSharpness(scores, fail = true))

        assertTrue(vm.state.value.analysisFailed)
        assertFalse(vm.state.value.analyzing)
        assertTrue(vm.state.value.best.isEmpty())
        assertEquals(2, vm.state.value.groups.size)
    }

    @Test
    fun `the message is cleared once shown`() {
        val vm = viewModel()
        vm.toggleGroup(vm.groupKey(0))
        vm.excludeSelected()

        vm.messageShown()

        assertNull(vm.state.value.message)
    }
}
