// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.settings

import androidx.lifecycle.ViewModel
import dev.photocleaner.domain.repository.ThemeSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The choice between the light and the dark colors. [dark] is null until the user chooses, and the app then follows the phone;
 * once they do, their choice holds and is remembered.
 */
class ThemeViewModel(private val settings: ThemeSettings) : ViewModel() {

    private val _dark = MutableStateFlow(settings.darkOverride)
    val dark: StateFlow<Boolean?> = _dark.asStateFlow()

    fun setDark(on: Boolean) {
        settings.darkOverride = on
        _dark.value = on
    }
}
