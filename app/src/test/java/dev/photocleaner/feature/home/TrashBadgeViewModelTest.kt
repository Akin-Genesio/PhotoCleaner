// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.home

import dev.photocleaner.data.TrashRepositoryImpl
import dev.photocleaner.data.db.DecisionEntity
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeMediaSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TrashBadgeViewModelTest {

    private val dao = FakeDecisionDao()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun row(id: Long, decision: Decision) =
        DecisionEntity(id, decision, sizeBytes = 0, dateTakenMillis = 0, bucketName = null, decidedAt = id)

    @Test
    fun `the count follows the database without a refresh`() = runBlocking {
        val vm = TrashBadgeViewModel(TrashRepositoryImpl(FakeMediaSource(), dao))
        assertEquals(0, vm.count.value)

        dao.upsert(row(1, Decision.TRASH))
        dao.upsert(row(2, Decision.TRASH))
        dao.upsert(row(3, Decision.KEEP))

        assertEquals(2, vm.count.value) // only what is in the trash

        dao.delete(1)
        assertEquals(1, vm.count.value)
    }
}
