// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.gallery

import dev.photocleaner.data.MediaRepositoryImpl
import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.photos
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

@OptIn(ExperimentalCoroutinesApi::class)
class ViewerViewModelTest {

    private val dao = FakeDecisionDao()
    // The real source hands items over newest first; the fake keeps whatever order it is given.
    private val source = FakeMediaSource(photos(4, 3, 2, 1))

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(startId: Long) = ViewerViewModel(
        repository = MediaRepositoryImpl(source, dao, clock = { 7L }, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined),
        source = ViewerSource.Filter(MediaFilter.All),
        startId = startId,
    )

    @Test
    fun `opens at the item that was tapped, with every item of the choice newest first`() {
        val vm = viewModel(startId = 2)

        assertFalse(vm.state.value.loading)
        assertEquals(listOf(4L, 3L, 2L, 1L), vm.state.value.items.map { it.id })
        assertEquals(2, vm.state.value.startIndex) // 4, 3, [2], 1
    }

    @Test
    fun `an id that is no longer in the gallery opens the first item`() {
        assertEquals(0, viewModel(startId = 99).state.value.startIndex)
    }

    @Test
    fun `trashing and keeping the current item record the decision`() {
        val vm = viewModel(startId = 3)
        val items = vm.state.value.items

        vm.trash(items[1]) // item 3
        vm.keep(items[0]) // item 4

        assertEquals(Decision.TRASH, dao.rows.getValue(3).decision)
        assertEquals(Decision.KEEP, dao.rows.getValue(4).decision)
        assertEquals(mapOf(3L to Decision.TRASH, 4L to Decision.KEEP), vm.state.value.decisions)
    }

    @Test
    fun `deciding the opposite replaces the earlier decision`() {
        val vm = viewModel(startId = 1)
        val item = vm.state.value.items.first()

        vm.keep(item)
        vm.trash(item)

        assertEquals(Decision.TRASH, dao.rows.getValue(item.id).decision)
    }

    @Test
    fun `a failed save is reported`() {
        val vm = viewModel(startId = 1)
        dao.failNextWrites = 1

        vm.trash(vm.state.value.items.first())

        assertTrue(vm.state.value.saveFailed)
    }

    @Test
    fun `a read error shows the error state, and loading again recovers`() {
        source.failWith = SecurityException("no permission")
        val vm = viewModel(startId = 1)
        assertTrue(vm.state.value.error)

        source.failWith = null
        vm.load()

        assertFalse(vm.state.value.error)
        assertEquals(4, vm.state.value.items.size)
    }

    @Test
    fun `items in the trash are not part of the viewer`() {
        runBlocking { dao.upsert(DecisionEntity(3, Decision.TRASH, 0, 0, null, 1)) }

        val vm = viewModel(startId = 2)

        assertEquals(listOf(4L, 2L, 1L), vm.state.value.items.map { it.id })
        assertEquals(1, vm.state.value.startIndex) // 4, [2], 1
    }

    @Test
    fun `trashing the current item removes it from the viewer, kept items stay`() {
        val vm = viewModel(startId = 3)
        val items = vm.state.value.items

        vm.keep(items[0]) // item 4 stays, marked as kept
        vm.trash(items[1]) // item 3 leaves

        assertEquals(listOf(4L, 2L, 1L), vm.state.value.items.map { it.id })
        assertEquals(Decision.KEEP, vm.state.value.decisions[4L])
    }

    @Test
    fun `a list of ids opens exactly those photos, in the order given`() {
        val vm = ViewerViewModel(
            repository = MediaRepositoryImpl(source, dao, clock = { 7L }, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined),
            source = ViewerSource.Ids(listOf(2, 4, 1)),
            startId = 4,
        )

        assertEquals(listOf(2L, 4L, 1L), vm.state.value.items.map { it.id })
        assertEquals(1, vm.state.value.startIndex)
    }

    @Test
    fun `an id that is no longer in the gallery is skipped`() {
        val vm = ViewerViewModel(
            repository = MediaRepositoryImpl(source, dao, computation = Dispatchers.Unconfined),
            source = ViewerSource.Ids(listOf(3, 99, 1)),
            startId = 1,
        )

        assertEquals(listOf(3L, 1L), vm.state.value.items.map { it.id })
    }
}
