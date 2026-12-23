// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SharedPreferencesThemeSettingsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun settings() = SharedPreferencesThemeSettings(context)

    @Test
    fun `nothing is chosen at first, so the app follows the phone`() {
        assertNull(settings().darkOverride)
    }

    @Test
    fun `both choices are there when the app opens again`() {
        settings().darkOverride = true
        assertEquals(true, settings().darkOverride)

        settings().darkOverride = false
        assertEquals(false, settings().darkOverride) // light is a choice too, not the same as none
    }

    @Test
    fun `clearing the choice goes back to following the phone`() {
        settings().darkOverride = true

        settings().darkOverride = null

        assertNull(settings().darkOverride)
    }
}
