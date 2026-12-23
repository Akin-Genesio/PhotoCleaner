// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import android.content.Context
import dev.photocleaner.domain.repository.ThemeSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** [ThemeSettings] kept in the app's private preferences. */
class SharedPreferencesThemeSettings(context: Context) : ThemeSettings {

    private val prefs = context.getSharedPreferences("theme_prefs", Context.MODE_PRIVATE)

    private val _darkOverride = MutableStateFlow(if (prefs.contains(KEY_DARK)) prefs.getBoolean(KEY_DARK, false) else null)
    override val darkOverride: StateFlow<Boolean?> = _darkOverride.asStateFlow()

    override fun setDark(on: Boolean) {
        prefs.edit().putBoolean(KEY_DARK, on).apply()
        _darkOverride.value = on
    }

    private companion object {
        const val KEY_DARK = "dark"
    }
}
