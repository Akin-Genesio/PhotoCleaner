// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.write

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * The set of ids a user has ticked in a grid. Shared by every screen that selects in bulk (trash,
 * gallery, albums, similar photos), so the rules live in one place.
 */
class SelectionState {
    private val picked = MutableStateFlow<Set<Long>>(emptySet())

    /** Raw selection. It can hold ids that left the screen; read through [within] to drop them. */
    val selected: StateFlow<Set<Long>> = picked

    fun toggle(id: Long) = picked.update { if (id in it) it - id else it + id }

    fun selectAll(ids: Collection<Long>) {
        picked.value = ids.toHashSet()
    }

    fun clear() {
        picked.value = emptySet()
    }

    companion object {
        /** [selection] without the ids that are no longer [present] (restored, deleted, pruned). */
        fun within(selection: Set<Long>, present: Set<Long>): Set<Long> = selection.filterTo(HashSet()) { it in present }
    }
}
