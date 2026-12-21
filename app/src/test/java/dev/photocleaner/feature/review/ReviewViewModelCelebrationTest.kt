// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import dev.photocleaner.data.MediaRepositoryImpl
import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.domain.model.Celebration
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.ReviewerLevel
import dev.photocleaner.domain.repository.InMemoryReviewerLog
import dev.photocleaner.domain.reviewer.ReviewerProgress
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.YearMonth
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelCelebrationTest {

    private val dao = FakeDecisionDao()
    private val day = 86_400_000L
    private val january = YearMonth.of(1970, 1)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(gallery: List<MediaItem>): ReviewViewModel {
        val repository = MediaRepositoryImpl(FakeMediaSource(gallery), dao, clock = { 50L }, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined)
        return ReviewViewModel(
            repository,
            celebrationCheck = ReviewCelebrations(repository, ReviewerProgress(InMemoryReviewerLog()), zone = { ZoneOffset.UTC }),
            computation = Dispatchers.Unconfined,
        ).also { it.load() }
    }

    /** Photos 1 and 2 are in January 1970, 10 and 11 in February (the queue starts with the oldest: 1, 2, 10, 11). */
    private val twoMonths = listOf(
        photo(1, "DCIM/Camera/", takenMillis = day),
        photo(2, "DCIM/Camera/", takenMillis = 2 * day),
        photo(10, "DCIM/Camera/", takenMillis = 40 * day),
        photo(11, "DCIM/Camera/", takenMillis = 41 * day),
    )

    private fun decidedBefore(count: Int) = runBlocking {
        repeat(count) { dao.upsert(DecisionEntity(5_000L + it, Decision.KEEP, sizeBytes = 0, dateTakenMillis = 0, bucketName = null, decidedAt = 1)) }
    }

    @Test
    fun `nothing to celebrate while the reviewed total is below 200`() {
        decidedBefore(150)
        val vm = viewModel(twoMonths)

        vm.keep()

        assertTrue(vm.celebrations.value.isEmpty())
    }

    @Test
    fun `reviewing the 200th item celebrates the milestone`() {
        decidedBefore(199)
        val vm = viewModel(twoMonths)

        vm.keep()

        assertEquals(listOf<Celebration>(Celebration.Milestone(200, ReviewerLevel.Intermediate)), vm.celebrations.value)
    }

    @Test
    fun `finishing a month celebrates it with the items of that month`() {
        val vm = viewModel(twoMonths)

        vm.keep() // 1
        assertTrue(vm.celebrations.value.isEmpty()) // 2 is still January
        vm.keep() // 2: January is done, February is not

        assertEquals(listOf<Celebration>(Celebration.MonthDone(january, 2, ReviewerLevel.Beginner)), vm.celebrations.value)
    }

    @Test
    fun `finishing everything celebrates it first, then the last month`() {
        val vm = viewModel(twoMonths.take(2))

        vm.keep()
        vm.trash()

        assertEquals(
            listOf(Celebration.AllDone(2), Celebration.MonthDone(january, 2, ReviewerLevel.Master)),
            vm.celebrations.value,
        )
    }

    @Test
    fun `the dialog takes them one at a time`() {
        val vm = viewModel(twoMonths.take(2))
        vm.keep()
        vm.keep()

        vm.celebrationShown()

        assertEquals(listOf<Celebration>(Celebration.MonthDone(january, 2, ReviewerLevel.Master)), vm.celebrations.value)
        vm.celebrationShown()
        assertTrue(vm.celebrations.value.isEmpty())
    }

    @Test
    fun `undoing and deciding again does not celebrate twice`() {
        val vm = viewModel(twoMonths.take(2))
        vm.keep()
        vm.keep()
        vm.celebrationShown()
        vm.celebrationShown()

        vm.undo()
        vm.keep()

        assertTrue(vm.celebrations.value.isEmpty())
    }
}
