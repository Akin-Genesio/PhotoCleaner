// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.photocleaner.domain.repository.clampGridColumns
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SharedPreferencesGallerySettingsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun settings() = SharedPreferencesGallerySettings(context)

    @Test
    fun `the first run starts at three columns`() {
        assertEquals(3, settings().columns)
    }

    @Test
    fun `a saved value is there when the app opens again`() {
        settings().columns = 5

        assertEquals(5, settings().columns) // a new instance, as after a restart
    }

    @Test
    fun `values outside the range are kept inside it`() {
        settings().columns = 40
        assertEquals(7, settings().columns)

        settings().columns = 0
        assertEquals(2, settings().columns)
    }

    @Test
    fun `an unreadable saved value falls back to the default`() {
        context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE).edit().putInt("columns", 99).commit()

        assertEquals(3, settings().columns)
    }

    @Test
    fun `clampGridColumns brings any value inside the range`() {
        assertEquals(2, clampGridColumns(-5))
        assertEquals(2, clampGridColumns(2))
        assertEquals(4, clampGridColumns(4))
        assertEquals(7, clampGridColumns(7))
        assertEquals(7, clampGridColumns(8))
    }
}
