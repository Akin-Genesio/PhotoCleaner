// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.gallery

import dev.photocleaner.data.AlbumRepositoryImpl
import dev.photocleaner.data.MediaRepositoryImpl
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.testing.FakeAlbumDao
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeGallerySettings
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.ZoneOffset

/** What an album's own grid can do on top of the ordinary one: take items out, choose the cover, rename, end the album. */
@OptIn(ExperimentalCoroutinesApi::class)
class GalleryAlbumActionsTest {

    private val whatsapp = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/"

    // Newest first: 4 and 3 are in the album, 3 comes from WhatsApp.
    private val source = FakeMediaSource(listOf(photo(5, "DCIM/Camera/"), photo(4, "DCIM/Camera/"), photo(3, whatsapp), photo(2, "DCIM/Camera/")))
    private val dao = FakeDecisionDao()
    private val albums = AlbumRepositoryImpl(FakeAlbumDao())
    private val repository = MediaRepositoryImpl(source, dao, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined, albums = albums)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        runBlocking { albums.add("Viagem", source.items.filter { it.id in setOf(4L, 3L) }) }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun grid(filter: MediaFilter = MediaFilter.InAlbum("Viagem")) = GalleryViewModel(
        repository, filter, FakeGallerySettings(), zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined, albumRepository = albums,
    ).also { it.load() }

    private fun ids(vm: GalleryViewModel) = vm.state.value.items.map { it.id }
    private fun members() = albums.albums.value.single().members

    @Test
    fun `an album grid shows its members, wherever they are, and knows which album it is`() {
        val vm = grid()

        assertEquals("Viagem", vm.albumName)
        assertEquals(listOf(4L, 3L), ids(vm))
    }

    @Test
    fun `an ordinary grid has no album actions`() {
        assertNull(grid(MediaFilter.All).albumName)
    }

    @Test
    fun `taking the selection out removes it from the album and from the grid, and leaves the photos in the gallery`() {
        val vm = grid()
        vm.toggle(3)

        vm.removeSelectedFromAlbum()

        assertEquals(setOf(4L), members())
        assertEquals(listOf(4L), ids(vm))
        assertEquals(emptySet<Long>(), vm.state.value.selected)
        assertEquals(listOf(5L, 4L, 3L, 2L), grid(MediaFilter.All).state.value.items.map { it.id })
    }

    @Test
    fun `sending to the trash from an album also takes the items out of it, and undo puts them back`() {
        val vm = grid()
        vm.toggle(4)

        vm.trashSelected()

        assertEquals(Decision.TRASH, dao.rows[4L]?.decision)
        assertEquals(setOf(3L), members())

        vm.undoLast()

        assertNull(dao.rows[4L])
        assertEquals(setOf(4L, 3L), members())
        assertEquals(listOf(4L, 3L), ids(vm))
    }

    @Test
    fun `keeping from an album leaves the album as it is`() {
        val vm = grid()
        vm.toggle(4)

        vm.keepSelected()

        assertEquals(setOf(4L, 3L), members())
    }

    @Test
    fun `sending to the trash outside an album does not touch the albums`() {
        val vm = grid(MediaFilter.All)
        vm.toggle(4)

        vm.trashSelected()

        assertEquals(setOf(4L, 3L), members()) // the item is hidden by the trash anyway
    }

    @Test
    fun `the cover is set from exactly one selected item`() {
        val vm = grid()
        vm.toggle(3)
        vm.toggle(4)
        vm.setCoverOfSelected() // two selected: nothing to do
        assertEquals(4L, albums.albums.value.single().coverId) // the first one that went in

        vm.toggle(4) // down to one
        vm.setCoverOfSelected()

        assertEquals(3L, albums.albums.value.single().coverId)
        assertEquals(emptySet<Long>(), vm.state.value.selected)
    }

    @Test
    fun `renaming keeps the items`() {
        val vm = grid()

        vm.renameAlbum("Férias")

        assertEquals(listOf("Férias"), albums.albums.value.map { it.name })
        assertEquals(setOf(4L, 3L), members())
    }

    @Test
    fun `ending the album leaves every photo in the gallery`() {
        val vm = grid()

        vm.deleteAlbum()

        assertEquals(emptyList<Any>(), albums.albums.value)
        assertEquals(listOf(5L, 4L, 3L, 2L), grid(MediaFilter.All).state.value.items.map { it.id })
    }

    @Test
    fun `a cover can be chosen from the album's own items without selecting`() {
        val vm = grid()

        vm.setCover(3)

        assertEquals(3L, albums.albums.value.single().coverId)
        assertEquals(emptySet<Long>(), vm.state.value.selected)
    }

    @Test
    fun `the album actions do nothing outside an album`() {
        val vm = grid(MediaFilter.All)

        vm.renameAlbum("X")
        vm.deleteAlbum()
        vm.toggle(4)
        vm.setCoverOfSelected()
        vm.setCover(4)

        assertEquals(listOf("Viagem"), albums.albums.value.map { it.name })
    }
}
