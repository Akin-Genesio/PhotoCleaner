// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import android.content.Context
import dev.photocleaner.domain.repository.MediaAccessSettings

/** [MediaAccessSettings] kept in the app's private preferences (not backed up, like the rest of the app's data). */
class SharedPreferencesMediaAccessSettings(context: Context) : MediaAccessSettings {

    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override var promptAnswered: Boolean
        get() = prefs.getBoolean(KEY_ANSWERED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_ANSWERED, value).apply()
        }

    override var permissionAsked: Boolean
        get() = prefs.getBoolean(KEY_ASKED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_ASKED, value).apply()
        }

    private companion object {
        const val KEY_ASKED = "permission_asked"
        const val FILE = "access_prefs"
        const val KEY_ANSWERED = "prompt_answered"
    }
}
