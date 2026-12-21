// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.gallery

import dev.photocleaner.data.MediaRepositoryImpl
import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.domain.model.Category
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeGallerySettings
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.photo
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
import java.time.YearMonth
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class GalleryViewModelTest {

    private val dao = FakeDecisionDao()
    private val gallery = listOf(
        photo(5, "DCIM/Camera/", takenMillis = 5_000),
        video(4, "Movies/", takenMillis = 4_000),
        photo(3, "WhatsApp/Media/WhatsApp Images/", takenMillis = 3_000),
        photo(2, "DCIM/Camera/", takenMillis = 2_000),
        photo(1, "DCIM/Camera/", takenMillis = 1_000),
    )
    private val source = FakeMediaSource(gallery)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val settings = FakeGallerySettings()

    private fun viewModel(filter: MediaFilter = MediaFilter.All) = GalleryViewModel(
        repository = MediaRepositoryImpl(source, dao, clock = { 50L }, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined),
        filter = filter,
        settings = settings,
        zone = { ZoneOffset.UTC },
        computation = Dispatchers.Unconfined,
    )

    private fun decided(id: Long, decision: Decision) = runBlocking {
        dao.upsert(DecisionEntity(id, decision, sizeBytes = 0, dateTakenMillis = 0, bucketName = null, decidedAt = 1))
    }

    private fun GalleryViewModel.ids() = state.value.items.map { it.id }

    @Test
    fun `starts loading, before anything is read`() {
        assertTrue(viewModel().state.value.loading)
    }

    @Test
    fun `loads every item of the choice, decided or not, newest first, grouped by month`() {
        decided(2, Decision.KEEP)
        val vm = viewModel()

        vm.load()

        assertFalse(vm.state.value.loading)
        assertEquals(listOf(5L, 4L, 3L, 2L, 1L), vm.ids())
        assertEquals(listOf(YearMonth.of(1970, 1)), vm.state.value.sections.map { it.month })
    }

    @Test
    fun `a category choice shows only its items`() {
        val vm = viewModel(MediaFilter.InCategory(Category.Camera))

        vm.load()

        assertEquals(listOf(5L, 2L, 1L), vm.ids())
    }

    @Test
    fun `marks follow the database, and the counters are the global kept and trashed totals`() {
        val vm = viewModel(MediaFilter.InCategory(Category.Camera))
        vm.load()
        decided(5, Decision.TRASH)
        decided(3, Decision.KEEP) // not in this choice, but the counters are global
        decided(2, Decision.KEEP)

        assertEquals(mapOf(5L to Decision.TRASH, 3L to Decision.KEEP, 2L to Decision.KEEP), vm.state.value.decisions)
        assertEquals(2, vm.state.value.kept)
        assertEquals(1, vm.state.value.trashed)
    }

    @Test
    fun `selection toggles, selects everything and clears`() {
        val vm = viewModel()
        vm.load()

        vm.toggle(2)
        vm.toggle(4)
        assertEquals(setOf(2L, 4L), vm.state.value.selected)
        assertTrue(vm.state.value.selecting)

        vm.toggle(2)
        assertEquals(setOf(4L), vm.state.value.selected)

        vm.selectAll()
        assertEquals(setOf(1L, 2L, 3L, 4L, 5L), vm.state.value.selected)

        vm.clearSelection()
        assertTrue(vm.state.value.selected.isEmpty())
        assertFalse(vm.state.value.selecting)
    }

    @Test
    fun `an item that left the gallery drops out of the selection`() {
        val vm = viewModel()
        vm.load()
        vm.toggle(1)
        vm.toggle(2)

        source.items = gallery.filter { it.id != 1L }
        vm.load()

        assertEquals(setOf(2L), vm.state.value.selected)
    }

    @Test
    fun `sending the selection to the trash records each item with its details, clears the selection and offers undo`() {
        val vm = viewModel()
        vm.load()
        vm.toggle(5)
        vm.toggle(2)

        vm.trashSelected()

        assertEquals(setOf(5L, 2L), dao.rows.keys)
        assertTrue(dao.rows.values.all { it.decision == Decision.TRASH })
        assertEquals(DecisionEntity(5, Decision.TRASH, 500, 5_000, null, 50), dao.rows[5])
        assertTrue(vm.state.value.selected.isEmpty())
        assertEquals(GalleryMessage.Trashed(2), vm.state.value.message)
    }

    @Test
    fun `keeping the selection records keep`() {
        val vm = viewModel()
        vm.load()
        vm.toggle(3)

        vm.keepSelected()

        assertEquals(Decision.KEEP, dao.rows.getValue(3).decision)
        assertEquals(GalleryMessage.Kept(1), vm.state.value.message)
    }

    @Test
    fun `undo restores what each item had before, whether nothing, keep or trash`() {
        decided(2, Decision.KEEP)
        decided(3, Decision.TRASH)
        val vm = viewModel()
        vm.load()
        vm.toggle(1) // had no decision
        vm.toggle(2) // was kept
        vm.toggle(3) // was already in the trash
        vm.trashSelected()
        assertTrue(dao.rows.values.all { it.decision == Decision.TRASH })

        vm.undoLast()

        assertNull(dao.rows[1])
        assertEquals(Decision.KEEP, dao.rows.getValue(2).decision)
        assertEquals(Decision.TRASH, dao.rows.getValue(3).decision)
        assertNull(vm.state.value.message)
    }

    @Test
    fun `undo with nothing to undo does nothing, and a second undo cannot repeat the first`() {
        val vm = viewModel()
        vm.load()
        vm.undoLast()
        assertTrue(dao.rows.isEmpty())

        vm.toggle(1)
        vm.keepSelected()
        vm.undoLast()
        decided(1, Decision.TRASH) // the user decided again, elsewhere
        vm.undoLast()

        assertEquals(Decision.TRASH, dao.rows.getValue(1).decision)
    }

    @Test
    fun `an action with nothing selected does nothing`() {
        val vm = viewModel()
        vm.load()

        vm.trashSelected()
        vm.keepSelected()

        assertTrue(dao.rows.isEmpty())
        assertNull(vm.state.value.message)
    }

    @Test
    fun `a failed save shows an error and does not crash`() {
        val vm = viewModel()
        vm.load()
        vm.toggle(1)
        dao.failNextWrites = 1

        vm.trashSelected()

        assertEquals(GalleryMessage.Error, vm.state.value.message)
        assertTrue(dao.rows.isEmpty())
    }

    @Test
    fun `a message is shown once and then cleared`() {
        val vm = viewModel()
        vm.load()
        vm.toggle(1)
        vm.keepSelected()

        vm.messageShown()

        assertNull(vm.state.value.message)
    }

    @Test
    fun `a read error shows the error state, and loading again recovers`() {
        source.failWith = SecurityException("no permission")
        val vm = viewModel()

        vm.load()
        assertTrue(vm.state.value.error)

        source.failWith = null
        vm.load()
        assertFalse(vm.state.value.error)
        assertEquals(5, vm.state.value.items.size)
    }

    @Test
    fun `items already kept stay in the grid, with their decision to mark them as reviewed`() {
        decided(2, Decision.KEEP)
        val vm = viewModel()

        vm.load()

        assertTrue(2L in vm.ids())
        assertEquals(Decision.KEEP, vm.state.value.decisions[2L])
    }

    @Test
    fun `items in the trash are not shown, in the list or in the month sections`() {
        decided(3, Decision.TRASH)
        decided(4, Decision.TRASH)
        val vm = viewModel()

        vm.load()

        assertEquals(listOf(5L, 2L, 1L), vm.ids())
        assertEquals(listOf(5L, 2L, 1L), vm.state.value.sections.flatMap { it.items }.map { it.id })
    }

    @Test
    fun `sending items to the trash makes them leave the grid, and undo brings them back`() {
        val vm = viewModel()
        vm.load()
        vm.toggle(5)
        vm.toggle(2)

        vm.trashSelected()
        assertEquals(listOf(4L, 3L, 1L), vm.ids())

        vm.undoLast()
        assertEquals(listOf(5L, 4L, 3L, 2L, 1L), vm.ids())
    }

    @Test
    fun `keeping items leaves them in the grid`() {
        val vm = viewModel()
        vm.load()
        vm.toggle(3)

        vm.keepSelected()

        assertEquals(listOf(5L, 4L, 3L, 2L, 1L), vm.ids())
        assertEquals(Decision.KEEP, vm.state.value.decisions[3L])
    }

    @Test
    fun `select all ticks only what the grid shows`() {
        decided(1, Decision.TRASH)
        val vm = viewModel()
        vm.load()

        vm.selectAll()

        assertEquals(setOf(5L, 4L, 3L, 2L), vm.state.value.selected)
    }

    @Test
    fun `an item that goes to the trash drops out of the selection`() {
        val vm = viewModel()
        vm.load()
        vm.toggle(1)
        vm.toggle(2)

        decided(1, Decision.TRASH) // sent to the trash somewhere else

        assertEquals(setOf(2L), vm.state.value.selected)
    }

    @Test
    fun `the count of a month only has what is shown`() {
        decided(5, Decision.TRASH)
        val vm = viewModel()

        vm.load()

        assertEquals(4, vm.state.value.sections.single().items.size)
    }

    @Test
    fun `the grid opens with the saved number of columns`() {
        settings.columns = 5

        assertEquals(5, viewModel().state.value.columns)
    }

    @Test
    fun `zooming changes the columns and remembers them`() {
        val vm = viewModel()

        vm.setColumns(2)

        assertEquals(2, vm.state.value.columns)
        assertEquals(2, settings.columns)
    }

    @Test
    fun `columns stay within the allowed range`() {
        val vm = viewModel()

        vm.setColumns(1)
        assertEquals(2, vm.state.value.columns)

        vm.setColumns(99)
        assertEquals(7, vm.state.value.columns)
        assertEquals(7, settings.columns)
    }

    @Test
    fun `zooming does not disturb the loaded items or the selection`() {
        val vm = viewModel()
        vm.load()
        vm.toggle(2)

        vm.setColumns(6)

        assertEquals(5, vm.state.value.items.size)
        assertEquals(setOf(2L), vm.state.value.selected)
    }
}
