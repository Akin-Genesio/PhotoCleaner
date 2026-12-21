// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import dev.photocleaner.data.MediaRepositoryImpl
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.burstPhoto
import dev.photocleaner.testing.photos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.ZoneOffset

/** What the review shows around the photo: how many shots were taken with it, and the space freed so far. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelContextTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(gallery: List<MediaItem>, freed: Long = 0L) = ReviewViewModel(
        MediaRepositoryImpl(FakeMediaSource(gallery), FakeDecisionDao(), clock = { 50L }, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined),
        freed = flowOf(freed),
        computation = Dispatchers.Unconfined,
    ).also { it.load() }

    private fun ReviewViewModel.current() = (state.value as ReviewUiState.Reviewing)

    @Test
    fun `a photo shot with others says how many, and a lone photo says none`() {
        // Three shots 3 s apart, and one an hour later; the queue starts with the oldest.
        val vm = viewModel(listOf(burstPhoto(1, 0), burstPhoto(2, 3_000), burstPhoto(3, 6_000), burstPhoto(4, 3_600_000)))

        assertEquals(1L, vm.current().current.id)
        assertEquals(2, vm.current().similar)

        vm.keep()
        vm.keep()
        vm.keep()
        assertEquals(4L, vm.current().current.id)
        assertEquals(0, vm.current().similar)
    }

    @Test
    fun `photos without a real capture date never claim to have similar ones`() {
        val vm = viewModel(photos(1, 2, 3))

        assertEquals(0, vm.current().similar)
    }

    @Test
    fun `the space freed so far is passed on for the header`() {
        val vm = viewModel(photos(1), freed = 8_700_000)

        assertEquals(8_700_000L, vm.freedBytes.value)
    }
}
