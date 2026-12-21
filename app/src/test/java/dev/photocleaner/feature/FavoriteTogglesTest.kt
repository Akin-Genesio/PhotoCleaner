// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature

import dev.photocleaner.data.FavoriteRepositoryImpl
import dev.photocleaner.data.MediaRepositoryImpl
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.PerceptualHash
import dev.photocleaner.domain.model.SimilarKind
import dev.photocleaner.domain.repository.PhotoAnalysisRepository
import dev.photocleaner.domain.write.MediaWrite
import dev.photocleaner.feature.gallery.GalleryViewModel
import dev.photocleaner.feature.gallery.ViewerSource
import dev.photocleaner.feature.gallery.ViewerViewModel
import dev.photocleaner.feature.review.ReviewViewModel
import dev.photocleaner.feature.similar.SimilarViewModel
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeGallerySettings
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.burstPhoto
import dev.photocleaner.testing.confirm
import dev.photocleaner.testing.photos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.ZoneOffset

/** The heart on every screen: it adds the item on screen to the favourites, or takes it out when it already is one. */
@OptIn(ExperimentalCoroutinesApi::class)
class FavoriteTogglesTest {

    private val dao = FakeDecisionDao()
    private val source = FakeMediaSource(photos(4, 3, 2, 1)) // newest first, as the gallery returns them
    private val favorites = FavoriteRepositoryImpl(source)
    private val repository = MediaRepositoryImpl(
        source, dao, clock = { 7L }, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined, favorites = favorites,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun write() = favorites.writes.progress.value.write
    private fun batch() = favorites.writes.progress.value.current?.map { it.id }

    // ---- review

    private fun review() = ReviewViewModel(repository, MediaFilter.All, favoriteRepository = favorites, computation = Dispatchers.Unconfined).also { it.load() }

    @Test
    fun `the review heart adds the card on screen to the favourites`() {
        val vm = review()

        vm.toggleFavorite()

        assertEquals(MediaWrite.Favorite(true), write())
        assertEquals(listOf(4L), batch())
        favorites.confirm(source, 4)
        assertEquals(setOf(4L), vm.favorites.value)
    }

    @Test
    fun `the review heart takes a favourite out, and decides nothing`() {
        source.favorites = setOf(4L)
        val vm = review()

        vm.toggleFavorite()

        assertEquals(MediaWrite.Favorite(false), write())
        assertEquals(listOf(4L), batch())
        assertEquals(emptyList<Any>(), runBlockingDecisions()) // no keep, no trash
    }

    private fun runBlockingDecisions() = dao.rows.values.toList()

    // ---- viewer

    private fun viewer() = ViewerViewModel(repository, ViewerSource.Filter(MediaFilter.All), startId = 3, favoriteRepository = favorites)

    @Test
    fun `the viewer heart switches the item it is given`() {
        val vm = viewer()
        val item = vm.state.value.items.first { it.id == 3L }

        vm.toggleFavorite(item)
        assertEquals(MediaWrite.Favorite(true), write())
        assertEquals(listOf(3L), batch())

        favorites.confirm(source, 3)
        vm.toggleFavorite(item)
        assertEquals(MediaWrite.Favorite(false), write())
        assertEquals(listOf(3L), batch())
    }

    // ---- gallery selection

    private fun gallery() = GalleryViewModel(
        repository, MediaFilter.All, FakeGallerySettings(),
        zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined, favoriteRepository = favorites,
    ).also { it.load() }

    @Test
    fun `the selection heart adds them all when not all are favourites, and clears the selection`() {
        source.favorites = setOf(2L)
        val vm = gallery()
        vm.toggle(2)
        vm.toggle(3)

        vm.favoriteSelected()

        assertEquals(MediaWrite.Favorite(true), write())
        assertEquals(listOf(3L), batch()) // 2 already is one
        assertEquals(emptySet<Long>(), vm.state.value.selected)
    }

    @Test
    fun `the selection heart takes them all out when they all are favourites`() {
        source.favorites = setOf(2L, 3L)
        val vm = gallery()
        vm.toggle(2)
        vm.toggle(3)

        vm.favoriteSelected()

        assertEquals(MediaWrite.Favorite(false), write())
        assertEquals(listOf(3L, 2L), batch()) // in the grid's order, newest first
    }

    @Test
    fun `the selection heart with nothing selected does nothing`() {
        gallery().favoriteSelected()

        assertNull(write())
    }

    // ---- similar photos

    private val noAnalysis = object : PhotoAnalysisRepository {
        override suspend fun scoresOf(items: List<MediaItem>) = emptyMap<Long, Double>()
        override suspend fun hashesOf(items: List<MediaItem>) = emptyMap<Long, PerceptualHash>()
        override suspend fun cachedHashesOf(items: List<MediaItem>) = emptyMap<Long, PerceptualHash>()
    }

    @Test
    fun `the heart of a photo in a group switches that photo`() {
        source.items = listOf(burstPhoto(1, 0), burstPhoto(2, 3_000))
        val vm = SimilarViewModel(
            repository, noAnalysis, SimilarKind.Camera,
            zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined, favoriteRepository = favorites,
        )

        vm.toggleFavorite(2)

        assertEquals(MediaWrite.Favorite(true), write())
        assertEquals(listOf(2L), batch())
    }

    // ---- the Favoritas grid

    private fun favoritesGallery() = GalleryViewModel(
        repository, MediaFilter.Favorites, FakeGallerySettings(),
        zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined, favoriteRepository = favorites,
    ).also { it.load() }

    @Test
    fun `the favourites grid lists only the favourites, and an item taken out of them leaves it`() {
        source.favorites = setOf(2L, 3L)
        val vm = favoritesGallery()
        assertEquals(listOf(3L, 2L), vm.state.value.items.map { it.id })
        assertEquals(listOf(3L, 2L), vm.state.value.sections.flatMap { it.items }.map { it.id })

        vm.toggle(2)
        vm.favoriteSelected() // they all are favourites: takes them out
        favorites.confirm(source, 2, favorite = false)

        assertEquals(listOf(3L), vm.state.value.items.map { it.id })
        assertEquals(emptySet<Long>(), vm.state.value.selected)
    }

    @Test
    fun `an ordinary grid keeps what is taken out of the favourites`() {
        source.favorites = setOf(2L)
        val vm = gallery()

        favorites.confirm(source, 2, favorite = false)

        assertEquals(listOf(4L, 3L, 2L, 1L), vm.state.value.items.map { it.id })
    }
}
