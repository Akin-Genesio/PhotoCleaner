// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.repository

import dev.photocleaner.domain.model.SortOrder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The order the user chose for reviewing and browsing: one value shared by every screen, so a change on one shows on
 * the others. [save] keeps it for the next time the app opens.
 */
class SortPreference(initial: SortOrder = SortOrder.NewestFirst, private val save: (SortOrder) -> Unit = {}) {
    private val _order = MutableStateFlow(initial)
    val order: StateFlow<SortOrder> = _order

    /** Switches between newest first and oldest first. */
    fun toggle() {
        val next = _order.value.other
        _order.value = next
        save(next)
    }
}
