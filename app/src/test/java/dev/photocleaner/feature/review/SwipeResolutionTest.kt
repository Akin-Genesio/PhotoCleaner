// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SwipeResolutionTest {

    private val width = 1000f
    private val fast = 800f // velocity threshold, px/s
    private val threshold = width * SwipeThresholdFraction

    private fun resolve(offset: Float, velocity: Float = 0f) = resolveSwipe(offset, velocity, width, fast)

    @Test
    fun `slow release past the threshold commits in the dragged direction`() {
        assertEquals(SwipeDirection.Right, resolve(offset = threshold + 50f))
        assertEquals(SwipeDirection.Left, resolve(offset = -(threshold + 50f)))
    }

    @Test
    fun `release exactly at the threshold commits`() {
        assertEquals(SwipeDirection.Right, resolve(offset = threshold))
        assertEquals(SwipeDirection.Left, resolve(offset = -threshold))
    }

    @Test
    fun `product rule - up to 25 percent of the width springs back, beyond it decides`() {
        // Literal numbers on purpose: changing SwipeThresholdFraction must break this test deliberately.
        assertEquals(SwipeDirection.Right, resolve(offset = 250f))
        assertEquals(SwipeDirection.Left, resolve(offset = -250f))
        assertNull(resolve(offset = 249f))
        assertNull(resolve(offset = -249f))
    }

    @Test
    fun `slow release short of the threshold springs back`() {
        assertNull(resolve(offset = threshold - 1f, velocity = 100f))
        assertNull(resolve(offset = -(threshold - 1f), velocity = -100f))
        assertNull(resolve(offset = 0f))
    }

    @Test
    fun `fast fling commits even after a small drag`() {
        assertEquals(SwipeDirection.Right, resolve(offset = 80f, velocity = 1500f))
        assertEquals(SwipeDirection.Left, resolve(offset = -80f, velocity = -1500f))
        assertEquals(SwipeDirection.Left, resolve(offset = 0f, velocity = -900f))
    }

    @Test
    fun `velocity exactly at the threshold counts as a fling`() {
        assertEquals(SwipeDirection.Right, resolve(offset = 10f, velocity = fast))
    }

    @Test
    fun `fast fling against a large drag pulls the card back`() {
        assertNull(resolve(offset = threshold + 50f, velocity = -1500f))
        assertNull(resolve(offset = -(threshold + 50f), velocity = 1500f))
    }

    @Test
    fun `fast fling against a tiny drag still follows the fling`() {
        // 3% of the width is finger jitter, not a deliberate pull in the other direction.
        assertEquals(SwipeDirection.Left, resolve(offset = 30f, velocity = -1500f))
    }

    @Test
    fun `unmeasured card never commits`() {
        assertNull(resolveSwipe(offset = 500f, velocity = 2000f, width = 0f, velocityThreshold = fast))
    }
}
