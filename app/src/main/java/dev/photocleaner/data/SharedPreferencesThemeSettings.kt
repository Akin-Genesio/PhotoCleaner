// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import android.content.Context
import dev.photocleaner.domain.repository.ThemeSettings

/** [ThemeSettings] kept in the app's private preferences. */
class SharedPreferencesThemeSettings(context: Context) : ThemeSettings {

    private val prefs = context.getSharedPreferences("theme_prefs", Context.MODE_PRIVATE)

    override var darkOverride: Boolean?
        get() = if (prefs.contains(KEY_DARK)) prefs.getBoolean(KEY_DARK, false) else null
        set(value) {
            prefs.edit().apply { if (value == null) remove(KEY_DARK) else putBoolean(KEY_DARK, value) }.apply()
        }

    private companion object {
        const val KEY_DARK = "dark"
    }
}
