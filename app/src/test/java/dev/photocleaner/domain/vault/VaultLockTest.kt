// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.vault

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultLockTest {

    private var now = 1_000L
    private val lock = VaultLock(now = { now }, timeoutMillis = 30_000)

    @Test
    fun `it starts closed and opens with unlock`() {
        assertFalse(lock.unlocked.value)
        lock.unlock()
        assertTrue(lock.unlocked.value)
    }

    @Test
    fun `a short look at another app leaves it open`() {
        lock.unlock()

        lock.onLeft()
        now += 29_000
        lock.onReturned()

        assertTrue(lock.unlocked.value)
    }

    @Test
    fun `more than the timeout away closes it`() {
        lock.unlock()

        lock.onLeft()
        now += 30_001
        lock.onReturned()

        assertFalse(lock.unlocked.value)
    }

    @Test
    fun `leaving while closed changes nothing, and coming back counts from the last departure`() {
        lock.onLeft()
        now += 60_000
        lock.onReturned()
        assertFalse(lock.unlocked.value)

        lock.unlock()
        lock.onLeft()
        now += 10_000
        lock.onReturned()
        now += 60_000
        lock.onReturned() // no new departure: nothing to count
        assertTrue(lock.unlocked.value)
    }

    @Test
    fun `lock closes at once`() {
        lock.unlock()
        lock.lock()
        assertFalse(lock.unlocked.value)
    }
}
