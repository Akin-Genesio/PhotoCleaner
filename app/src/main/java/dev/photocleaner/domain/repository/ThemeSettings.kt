// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.repository

import kotlinx.coroutines.flow.StateFlow

/** What the app remembers about its colors, and a way to follow it live. */
interface ThemeSettings {
    /** The user's choice: true for the dark colors, false for the light ones, null while they have not chosen (the app follows the phone). */
    val darkOverride: StateFlow<Boolean?>

    /** Makes the choice, keeps it for the next time and tells everyone who follows [darkOverride]. */
    fun setDark(on: Boolean)
}
