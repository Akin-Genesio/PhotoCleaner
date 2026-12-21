// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.explore

import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewedFractionTest {

    @Test
    fun `the bar is the share already reviewed, full once nothing is left`() {
        assertEquals(0f, reviewedFraction(total = 100, pending = 100), 0f)
        assertEquals(0.25f, reviewedFraction(total = 100, pending = 75), 0.0001f)
        assertEquals(1f, reviewedFraction(total = 100, pending = 0), 0f)
    }

    @Test
    fun `an empty list has an empty bar, not a division by zero`() {
        assertEquals(0f, reviewedFraction(total = 0, pending = 0), 0f)
    }
}
