// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import android.content.Context
import dev.photocleaner.domain.repository.ReviewerLog
import java.time.YearMonth

/** [ReviewerLog] kept in the app's private preferences. */
class SharedPreferencesReviewerLog(context: Context) : ReviewerLog {

    private val prefs = context.getSharedPreferences("reviewer_prefs", Context.MODE_PRIVATE)

    override var highestReviewed: Int
        get() = prefs.getInt("highest_reviewed", 0)
        set(value) {
            prefs.edit().putInt("highest_reviewed", value).apply()
        }

    override var master: Boolean
        get() = prefs.getBoolean("master", false)
        set(value) {
            prefs.edit().putBoolean("master", value).apply()
        }

    override var celebratedMilestone: Int
        get() = prefs.getInt("celebrated_milestone", 0)
        set(value) {
            prefs.edit().putInt("celebrated_milestone", value).apply()
        }

    override var allCelebrated: Boolean
        get() = prefs.getBoolean("all_celebrated", false)
        set(value) {
            prefs.edit().putBoolean("all_celebrated", value).apply()
        }

    override fun monthCelebrated(month: YearMonth): Boolean = month.toString() in months()

    override fun markMonthCelebrated(month: YearMonth) {
        prefs.edit().putStringSet("celebrated_months", months() + month.toString()).apply()
    }

    private fun months(): Set<String> = prefs.getStringSet("celebrated_months", emptySet()).orEmpty()

    /** Forgets everything, so the debug build can see the congratulations again. */
    fun reset() {
        prefs.edit().clear().apply()
    }
}
