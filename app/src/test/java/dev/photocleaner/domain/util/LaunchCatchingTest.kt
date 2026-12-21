// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.util

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchCatchingTest {

    private val scope = CoroutineScope(Job() + Dispatchers.Unconfined)

    @Test
    fun `the block runs and nothing is reported when it succeeds`() {
        var ran = false
        var error: Exception? = null

        scope.launchCatching(onError = { error = it }) { ran = true }

        assertTrue(ran)
        assertNull(error)
    }

    @Test
    fun `a failure goes to onError instead of escaping`() {
        var error: Exception? = null

        scope.launchCatching(onError = { error = it }) { throw IllegalStateException("boom") }

        assertEquals("boom", error?.message)
    }

    @Test
    fun `cancelling is not reported as an error`() = runBlocking {
        var error: Exception? = null
        val started = CompletableDeferred<Unit>()
        val job = scope.launchCatching(onError = { error = it }) {
            started.complete(Unit)
            CompletableDeferred<Unit>().await() // suspends until cancelled
        }
        started.await()

        job.cancelAndJoin()

        assertNull(error)
        assertTrue(job.isCancelled)
    }
}
