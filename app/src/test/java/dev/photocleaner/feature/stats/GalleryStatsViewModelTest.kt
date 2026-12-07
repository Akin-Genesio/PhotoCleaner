package dev.photocleaner.feature.stats

import dev.photocleaner.data.MediaRepositoryImpl
import dev.photocleaner.domain.repository.MediaRepository
import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.domain.model.Category
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.photos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class GalleryStatsViewModelTest {

    private val dao = FakeDecisionDao()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(source: FakeMediaSource, trashCount: Flow<Int> = flowOf(0)) =
        GalleryStatsViewModel(
            MediaRepositoryImpl(source, dao, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined),
            trashCount,
        )

    private fun GalleryStatsViewModel.ready() = (state.value as StatsUiState.Ready).stats

    @Test
    fun `starts loading, before anything is read`() {
        val vm = viewModel(FakeMediaSource(photos(1, 2, 3)))

        assertEquals(StatsUiState.Loading, vm.state.value)
    }

    @Test
    fun `refresh reads the gallery`() {
        val vm = viewModel(FakeMediaSource(photos(1, 2, 3)))

        vm.refresh()

        val stats = vm.ready()
        assertEquals(3, stats.all.total)
        assertEquals(3, stats.all.pending)
        assertEquals(3, stats.categories.getValue(Category.Camera).total) // test photos sit in the Camera album
    }

    @Test
    fun `counts follow decisions made in the meantime`() {
        val vm = viewModel(FakeMediaSource(photos(1, 2, 3)))
        vm.refresh()
        assertEquals(3, vm.ready().all.pending)

        runBlocking { dao.upsert(DecisionEntity(1, Decision.KEEP, 0, 0, null, 0)) }
        vm.refresh()

        assertEquals(2, vm.ready().all.pending)
        assertEquals(2, vm.ready().categories.getValue(Category.Camera).pending)
    }

    @Test
    fun `the trash count follows the database without a refresh`() {
        val inTrash = MutableStateFlow(0)
        val vm = viewModel(FakeMediaSource(photos(1)), trashCount = inTrash)
        assertEquals(0, vm.trashCount.value)

        inTrash.value = 18

        assertEquals(18, vm.trashCount.value)
    }

    @Test
    fun `a read error shows the error state and retrying recovers`() {
        val source = FakeMediaSource(photos(1)).apply { failWith = SecurityException("no permission") }
        val vm = viewModel(source)

        vm.refresh()
        assertTrue(vm.state.value is StatsUiState.Error)

        source.failWith = null
        vm.refresh()
        assertEquals(1, vm.ready().all.total)
    }
}
