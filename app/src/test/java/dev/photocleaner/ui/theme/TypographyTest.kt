// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test

class TypographyTest {

    @Test
    fun `secondary text is never smaller than 14 sp, and badges never smaller than 12 sp`() {
        assertTrue(AppTypography.bodySmall.fontSize.value >= 14f)
        assertTrue(AppTypography.bodyMedium.fontSize.value >= 14f)
        assertTrue(AppTypography.labelMedium.fontSize.value >= 14f)
        assertTrue(AppTypography.labelLarge.fontSize.value >= 14f)
        assertTrue(AppTypography.labelSmall.fontSize.value >= 12f)
    }
}
