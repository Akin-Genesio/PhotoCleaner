// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.gallery

import org.junit.Assert.assertEquals
import org.junit.Test

class PinchStepsTest {

    @Test
    fun `opening the fingers enough makes thumbnails one step bigger, not before`() {
        val steps = PinchSteps(3)

        assertEquals(3, steps.onScale(1.29f))
        assertEquals(2, steps.onScale(1.01f)) // the total passes 1.3
    }

    @Test
    fun `closing the fingers enough makes thumbnails one step smaller, not before`() {
        val steps = PinchSteps(3)

        assertEquals(3, steps.onScale(0.78f))
        assertEquals(4, steps.onScale(0.98f)) // 0.78 * 0.98 = 0.764, the total passes 0.77
    }

    @Test
    fun `small movements across many events add up`() {
        val steps = PinchSteps(4)

        repeat(10) { steps.onScale(1.03f) } // about 1.34 in total

        assertEquals(3, steps.columns)
    }

    @Test
    fun `a big pinch can take several steps at once`() {
        assertEquals(2, PinchSteps(5).onScale(2.5f)) // 5 -> 4 -> 3 -> 2 as the total keeps passing 1.3
        assertEquals(6, PinchSteps(3).onScale(0.4f)) // 0.4 is three closing steps (0.77^3 = 0.46)
    }

    @Test
    fun `it stops at two columns and at seven`() {
        assertEquals(2, PinchSteps(2).onScale(3f))
        assertEquals(7, PinchSteps(7).onScale(0.2f))
    }

    @Test
    fun `pinching past a limit is not stored for the way back`() {
        val steps = PinchSteps(2)
        steps.onScale(3f) // already at the biggest thumbnails

        // Closing a little must start from nothing, not from the overshoot.
        assertEquals(2, steps.onScale(0.9f))
        assertEquals(3, steps.onScale(0.8f)) // 0.9 * 0.8 = 0.72, below 0.77
    }

    @Test
    fun `a step resets the running total, so the next one needs a fresh pinch`() {
        val steps = PinchSteps(4)
        steps.onScale(1.4f) // one step: 4 -> 3

        assertEquals(3, steps.onScale(1.1f))
    }

    @Test
    fun `a zero or negative factor is ignored`() {
        val steps = PinchSteps(3)

        assertEquals(3, steps.onScale(0f))
        assertEquals(3, steps.onScale(-1f))
    }
}
