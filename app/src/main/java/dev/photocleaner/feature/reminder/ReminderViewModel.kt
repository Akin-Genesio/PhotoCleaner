// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.reminder

import androidx.lifecycle.ViewModel
import dev.photocleaner.domain.repository.ReminderSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ReminderUiState(
    /** The user wants the reminder. */
    val enabled: Boolean = true,
    /** Android lets the app show notifications (on Android 13+ that is the permission). */
    val allowed: Boolean = true,
    /** The first-run question is due: the user has not answered it yet. */
    val promptDue: Boolean = false,
) {
    /** On, but Android would not show it: the settings say so instead of staying quiet. */
    val blocked: Boolean get() = enabled && !allowed
}

/**
 * The reminder to review new photos: whether it is on, whether Android lets it show, and the first-run question. The
 * schedule of the check follows the switch; the permission is asked by the screen, which then calls [refresh].
 *
 * @param schedule starts (true) or stops (false) the periodic check.
 * @param notificationsAllowed reads whether Android lets the app show notifications now.
 */
class ReminderViewModel(
    private val settings: ReminderSettings,
    private val schedule: (Boolean) -> Unit,
    private val notificationsAllowed: () -> Boolean,
) : ViewModel() {

    private val _state = MutableStateFlow(read())
    val state: StateFlow<ReminderUiState> = _state.asStateFlow()

    private fun read() = ReminderUiState(
        enabled = settings.enabled,
        allowed = notificationsAllowed(),
        promptDue = !settings.promptAnswered,
    )

    /** Reads the state again: the user may have changed the notification permission outside the app. */
    fun refresh() {
        _state.update { it.copy(allowed = notificationsAllowed()) }
    }

    fun setEnabled(on: Boolean) {
        settings.enabled = on
        schedule(on)
        _state.update { it.copy(enabled = on, allowed = notificationsAllowed()) }
    }

    /** The user answered the first-run question: [accept] turns the reminder on, otherwise it stays off. */
    fun answerPrompt(accept: Boolean) {
        settings.promptAnswered = true
        _state.update { it.copy(promptDue = false) }
        setEnabled(accept)
    }
}
