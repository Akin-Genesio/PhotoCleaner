// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.settings

import androidx.lifecycle.ViewModel
import dev.photocleaner.domain.repository.MediaAccessSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AccessUiState(
    /** Whether the user granted the media-management access. */
    val granted: Boolean = false,
    /** Whether the system has the access at all (Android 12 and newer). */
    val available: Boolean = true,
    /** The explanation is due: not granted, available, and the user has not answered it yet. */
    val showPrompt: Boolean = false,
)

/**
 * The media-management access: whether it is granted, and when to ask for it. The app asks once, with its own
 * explanation, and remembers the answer; the settings screen lets the user change their mind later. Whether
 * the access is on is read from the system each time ([refresh]), since the user grants it outside the app.
 *
 * @param isGranted reads the system's state.
 */
class AccessViewModel(
    private val settings: MediaAccessSettings,
    private val available: Boolean,
    private val isGranted: () -> Boolean,
) : ViewModel() {

    private val _state = MutableStateFlow(read())
    val state: StateFlow<AccessUiState> = _state.asStateFlow()

    /** Reads the system again: call when the screen comes back, since the grant happens in the system's settings. */
    fun refresh() {
        _state.value = read()
    }

    /** The user answered the explanation (allowed or not now); it is not shown again. */
    fun promptAnswered() {
        settings.promptAnswered = true
        refresh()
    }

    /** Right now, without waiting for [refresh]: what a screen needs at the moment of an action. */
    fun grantedNow(): Boolean = isGranted()

    private fun read(): AccessUiState {
        val granted = available && isGranted()
        return AccessUiState(granted = granted, available = available, showPrompt = available && !granted && !settings.promptAnswered)
    }
}
