// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.repository

/** What the app remembers about its colors. */
interface ThemeSettings {
    /** The user's choice: true for the dark colors, false for the light ones, null while they have not chosen (the app follows the phone). */
    var darkOverride: Boolean?
}
