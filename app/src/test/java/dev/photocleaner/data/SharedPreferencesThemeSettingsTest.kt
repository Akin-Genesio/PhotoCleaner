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
        assertNull(settings().darkOverride.value)
    }

    @Test
    fun `both choices are there when the app opens again`() {
        settings().setDark(true)
        assertEquals(true, settings().darkOverride.value) // a new instance, as after a restart

        settings().setDark(false)
        assertEquals(false, settings().darkOverride.value) // light is a choice too, not the same as none
    }

    @Test
    fun `choosing tells whoever follows the choice at once`() {
        val settings = settings()
        val seen = mutableListOf<Boolean?>()
        seen += settings.darkOverride.value

        settings.setDark(true)
        seen += settings.darkOverride.value

        assertEquals(listOf(null, true), seen)
    }
}
