// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.settings

import dev.photocleaner.domain.repository.ThemeSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThemeViewModelTest {

    private class FakeThemeSettings(override var darkOverride: Boolean? = null) : ThemeSettings

    @Test
    fun `with no choice made the state is none, so the screen follows the phone`() {
        assertNull(ThemeViewModel(FakeThemeSettings()).dark.value)
    }

    @Test
    fun `a saved choice is the starting state`() {
        assertEquals(true, ThemeViewModel(FakeThemeSettings(darkOverride = true)).dark.value)
    }

    @Test
    fun `choosing updates the state and saves it`() {
        val settings = FakeThemeSettings()
        val vm = ThemeViewModel(settings)

        vm.setDark(true)
        assertEquals(true, vm.dark.value)
        assertEquals(true, settings.darkOverride)

        vm.setDark(false)
        assertEquals(false, vm.dark.value)
        assertEquals(false, settings.darkOverride)
    }
}
