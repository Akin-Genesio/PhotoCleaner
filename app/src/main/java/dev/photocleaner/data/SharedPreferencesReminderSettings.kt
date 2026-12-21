// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import android.content.Context
import dev.photocleaner.domain.repository.ReminderSettings

/** [ReminderSettings] kept in the app's private preferences. */
class SharedPreferencesReminderSettings(context: Context) : ReminderSettings {

    private val prefs = context.getSharedPreferences("reminder_prefs", Context.MODE_PRIVATE)

    override var enabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(value) {
            prefs.edit().putBoolean("enabled", value).apply()
        }

    override var baselineSeconds: Long
        get() = prefs.getLong("baseline_seconds", 0L)
        set(value) {
            prefs.edit().putLong("baseline_seconds", value).apply()
        }

    override var promptAnswered: Boolean
        get() = prefs.getBoolean("prompt_answered", false)
        set(value) {
            prefs.edit().putBoolean("prompt_answered", value).apply()
        }
}
