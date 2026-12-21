// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import android.content.Context
import dev.photocleaner.domain.repository.VaultSettings

/** [VaultSettings] kept in the app's private preferences. */
class SharedPreferencesVaultSettings(context: Context) : VaultSettings {

    private val prefs = context.getSharedPreferences("vault_prefs", Context.MODE_PRIVATE)

    override var noticeAccepted: Boolean
        get() = prefs.getBoolean("notice_accepted", false)
        set(value) {
            prefs.edit().putBoolean("notice_accepted", value).apply()
        }
}
