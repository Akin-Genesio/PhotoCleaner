// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature

import dev.photocleaner.data.AlbumRepositoryImpl
import dev.photocleaner.data.MediaRepositoryImpl
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.feature.gallery.ViewerSource
import dev.photocleaner.feature.gallery.ViewerViewModel
import dev.photocleaner.feature.review.ReviewViewModel
import dev.photocleaner.testing.FakeAlbumDao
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.ZoneOffset

/** Seen through an album, sending an item to the trash also takes it out of that album, in the swipe review and the viewer. */
@OptIn(ExperimentalCoroutinesApi::class)
class TrashFromAlbumTest {

    private val dao = FakeDecisionDao()
    private val source = FakeMediaSource(photos(3, 2, 1))
    private val albums = AlbumRepositoryImpl(FakeAlbumDao())
    private val repository = MediaRepositoryImpl(
        source, dao, clock = { 7L }, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined, albums = albums,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        runBlocking { albums.add("Viagem", source.items.take(2)) } // 3 and 2
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun members() = albums.albums.value.single().members

    private fun review(filter: MediaFilter) = ReviewViewModel(repository, filter, computation = Dispatchers.Unconfined).also { it.load() }

    @Test
    fun `the review of an album takes a trashed card out of the album, and undo puts it back`() {
        val vm = review(MediaFilter.InAlbum("Viagem"))

        vm.trash()

        assertEquals(Decision.TRASH, dao.rows[3L]?.decision)
        assertEquals(setOf(2L), members())

        vm.undo()

        assertNull(dao.rows[3L])
        assertEquals(setOf(3L, 2L), members())
    }

    @Test
    fun `keeping a card of an album leaves the album alone`() {
        val vm = review(MediaFilter.InAlbum("Viagem"))

        vm.keep()

        assertEquals(setOf(3L, 2L), members())
    }

    @Test
    fun `the review of everything does not touch the albums when it trashes`() {
        val vm = review(MediaFilter.All)

        vm.trash()

        assertEquals(setOf(3L, 2L), members())
    }

    private fun viewer(filter: MediaFilter) = ViewerViewModel(repository, ViewerSource.Filter(filter), startId = 3)

    @Test
    fun `the viewer of an album takes a trashed item out of the album`() {
        val vm = viewer(MediaFilter.InAlbum("Viagem"))

        vm.trash(vm.state.value.items.first { it.id == 3L })

        assertEquals(Decision.TRASH, dao.rows[3L]?.decision)
        assertEquals(setOf(2L), members())
    }

    @Test
    fun `the viewer of everything leaves the albums alone`() {
        val vm = viewer(MediaFilter.All)

        vm.trash(vm.state.value.items.first { it.id == 3L })

        assertEquals(setOf(3L, 2L), members())
    }

    @Test
    fun `the repository takes items out of the album only when sending to the trash from it`() = runBlocking {
        val items = source.items.take(2)

        repository.decideAll(items, Decision.KEEP, within = MediaFilter.InAlbum("Viagem"))
        assertEquals(setOf(3L, 2L), members()) // keeping leaves the album alone

        repository.decideAll(items, Decision.TRASH, within = MediaFilter.All)
        assertEquals(setOf(3L, 2L), members()) // so does trashing from a choice that is not an album

        val before = repository.decideAll(items, Decision.TRASH, within = MediaFilter.InAlbum("viagem")) // case is ignored
        assertEquals(emptySet<Long>(), members())

        repository.restoreDecisions(before, within = MediaFilter.InAlbum("viagem"))
        assertEquals(setOf(3L, 2L), members())
    }
}
