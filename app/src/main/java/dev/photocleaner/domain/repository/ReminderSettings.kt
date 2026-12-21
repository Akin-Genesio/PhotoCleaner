// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.repository

/** What the app remembers about the reminder to review new photos and videos. */
interface ReminderSettings {
    /** Whether the reminder is on. It starts on: the first-run question can turn it off. */
    var enabled: Boolean

    /** Items added to the phone after this moment (seconds) are the new ones; 0 until it is first set. */
    var baselineSeconds: Long

    /** True once the user answered the first-run question, either way, so it is not shown again. */
    var promptAnswered: Boolean
}
