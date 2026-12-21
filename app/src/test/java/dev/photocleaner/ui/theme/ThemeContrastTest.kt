// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text must stay readable on the colors it sits on: at least 4.5:1 (WCAG AA) in both themes. */
class ThemeContrastTest {

    private fun ratio(a: Color, b: Color): Double {
        val l1 = a.luminance().toDouble() + 0.05
        val l2 = b.luminance().toDouble() + 0.05
        return maxOf(l1, l2) / minOf(l1, l2)
    }

    private fun pairs(scheme: ColorScheme) = listOf(
        "onPrimary/primary" to (scheme.onPrimary to scheme.primary),
        "onPrimaryContainer/primaryContainer" to (scheme.onPrimaryContainer to scheme.primaryContainer),
        "onSecondaryContainer/secondaryContainer" to (scheme.onSecondaryContainer to scheme.secondaryContainer),
        "onSurface/surface" to (scheme.onSurface to scheme.surface),
        "onBackground/background" to (scheme.onBackground to scheme.background),
        "onSurfaceVariant/surfaceVariant" to (scheme.onSurfaceVariant to scheme.surfaceVariant),
        "onSurfaceVariant/surface" to (scheme.onSurfaceVariant to scheme.surface),
        "onError/error" to (scheme.onError to scheme.error),
        "onErrorContainer/errorContainer" to (scheme.onErrorContainer to scheme.errorContainer),
        "primary/surface" to (scheme.primary to scheme.surface),
    )

    private fun check(name: String, scheme: ColorScheme) {
        val weak = pairs(scheme).filter { (_, p) -> ratio(p.first, p.second) < 4.5 }.map { (label, p) -> "$label ${"%.2f".format(ratio(p.first, p.second))}" }
        assertTrue("$name theme has weak contrast: $weak", weak.isEmpty())
    }

    @Test
    fun `light theme is readable`() = check("light", LightColors)

    @Test
    fun `dark theme is readable`() = check("dark", DarkColors)

    @Test
    fun `white icons and text on the keep and delete buttons are readable`() {
        assertTrue(ratio(Color.White, KeepGreen) >= 4.5)
        assertTrue(ratio(Color.White, TrashRed) >= 4.5)
    }
}
