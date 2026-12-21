// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.albums

import dev.photocleaner.data.AlbumRepositoryImpl
import dev.photocleaner.data.MediaRepositoryImpl
import dev.photocleaner.domain.model.AlbumNameProblem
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class AlbumsViewModelTest {

    private val source = FakeMediaSource(listOf(photo(3, "DCIM/Camera/"), photo(2, "DCIM/Camera/"), photo(1, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/")))
    private val albums = AlbumRepositoryImpl(FakeAlbumDao())
    private val media = MediaRepositoryImpl(source, FakeDecisionDao(), zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined, albums = albums)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        runBlocking { albums.add("Viagem", source.items.take(1)) }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = AlbumsViewModel(albums, media).also { it.load() }

    private fun members(name: String) = albums.albums.value.first { it.name == name }.members

    @Test
    fun `the albums that exist are listed once loaded, with their covers`() {
        val vm = viewModel()

        assertFalse(vm.state.value.loading)
        assertEquals(listOf("Viagem"), vm.state.value.albums.map { it.name })
        assertEquals(3L, vm.state.value.albums.single().cover?.id)
    }

    @Test
    fun `a name is checked against the albums that exist, ignoring case`() {
        val vm = viewModel()

        assertEquals(AlbumNameProblem.Taken, vm.nameProblem("VIAGEM"))
        assertEquals(AlbumNameProblem.Empty, vm.nameProblem(""))
        assertNull(vm.nameProblem("Festa"))
        assertNull(vm.nameProblem("viagem", except = "Viagem")) // renaming it to itself is not a clash
    }

    @Test
    fun `a name that matches an album joins it`() {
        val vm = viewModel()

        vm.add(source.items.drop(1), "viagem", cover = null)

        assertEquals(setOf(3L, 2L, 1L), members("Viagem"))
        assertEquals(1, albums.albums.value.size)
    }

    @Test
    fun `any other name starts a new album, trimmed, with the chosen cover`() {
        val vm = viewModel()

        vm.add(source.items.take(2), "  Festa de 2026 ", cover = 2)

        assertEquals(setOf(3L, 2L), members("Festa de 2026"))
        assertEquals(2L, albums.albums.value.first { it.name == "Festa de 2026" }.coverId)
    }

    @Test
    fun `a photo from another app joins an album like any other, and does not move`() {
        val vm = viewModel()
        val whatsapp = source.items.first { it.id == 1L }

        vm.add(listOf(whatsapp), "Festa", cover = null)

        assertEquals(setOf(1L), members("Festa"))
        assertEquals("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/", source.items.first { it.id == 1L }.relativePath)
    }
}
