// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.widget

import dev.photocleaner.data.AlbumRepositoryImpl
import dev.photocleaner.data.FavoriteRepositoryImpl
import dev.photocleaner.data.MediaRepositoryImpl
import dev.photocleaner.domain.model.Category
import dev.photocleaner.domain.model.WidgetSource
import dev.photocleaner.testing.InMemoryWidgetSettings
import dev.photocleaner.domain.widget.WidgetPhotos
import dev.photocleaner.testing.FakeAlbumDao
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.photo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class PhotoOfTheDayViewModelTest {

    private val source = FakeMediaSource(listOf(photo(1, "DCIM/Camera/"), photo(2, "DCIM/Camera/"), photo(3, "Pictures/Instagram/")))
    private val favorites = FavoriteRepositoryImpl(source)
    private val albums = AlbumRepositoryImpl(FakeAlbumDao())
    private val media = MediaRepositoryImpl(
        source, FakeDecisionDao(), favorites = favorites, albums = albums, clock = { 7L }, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined,
    )
    private val settings = InMemoryWidgetSettings()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        runBlocking { albums.add("Viagem", source.items.take(1)) }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = PhotoOfTheDayViewModel(WidgetPhotos(media, favorites, albums, settings), settings, albums).also { it.load() }

    @Test
    fun `it loads the saved source, the albums, the count and today's photo`() {
        val state = viewModel().state.value

        assertTrue(!state.loading)
        assertEquals(WidgetSource(), state.source)
        assertEquals(listOf("Viagem"), state.albums)
        assertEquals(3, state.count) // camera and instagram
        assertNotNull(state.today)
    }

    @Test
    fun `changing the source saves it and recounts`() = runBlocking {
        val vm = viewModel()

        vm.update { it.copy(categories = setOf(Category.Instagram)) }

        assertEquals(1, vm.state.value.count)
        assertEquals(setOf(Category.Instagram), settings.source().categories)
    }

    @Test
    fun `choosing all counts every photo`() {
        val vm = viewModel()

        vm.update { it.copy(all = true, categories = emptySet()) }

        assertEquals(3, vm.state.value.count)
    }

    @Test
    fun `an empty source has no count and no photo`() {
        val vm = viewModel()

        vm.update { it.copy(categories = emptySet()) }

        assertEquals(0, vm.state.value.count)
        assertEquals(null, vm.state.value.today)
    }
}
