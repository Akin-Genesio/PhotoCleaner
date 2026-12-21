// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.repository.TrashRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** Items in the trash, for the badge on the home screen. Follows the database, so it needs no refresh. */
class TrashBadgeViewModel(repository: TrashRepository) : ViewModel() {
    val count: StateFlow<Int> = repository.observeTrashCount().stateIn(viewModelScope, SharingStarted.Eagerly, 0)
}
