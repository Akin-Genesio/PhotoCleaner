// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.model.VaultItem
import dev.photocleaner.domain.repository.VaultRepository
import dev.photocleaner.domain.util.launchCatching
import dev.photocleaner.domain.vault.VaultLock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

sealed interface VaultMessage {
    data class Restored(val count: Int, val asked: Int) : VaultMessage
    data object Error : VaultMessage
}

data class VaultUiState(
    val unlocked: Boolean = false,
    val items: List<VaultItem> = emptyList(),
    val selected: Set<String> = emptySet(),
    /** The item being looked at, or null for the grid. */
    val viewing: String? = null,
    val message: VaultMessage? = null,
) {
    val selecting: Boolean get() = selected.isNotEmpty()
}

/**
 * What is in the vault, and what can be done to it once it is open. The items are only read while the vault is
 * unlocked; closing it also closes any item being viewed and clears the selection.
 *
 * @param writeScope where restoring and deleting run, so leaving the screen does not cancel them half way.
 */
class VaultViewModel(
    private val vault: VaultRepository,
    private val lock: VaultLock,
    writeScope: CoroutineScope? = null,
) : ViewModel() {

    private val writeScope: CoroutineScope = writeScope ?: viewModelScope

    private val selected = MutableStateFlow<Set<String>>(emptySet())
    private val viewing = MutableStateFlow<String?>(null)
    private val message = MutableStateFlow<VaultMessage?>(null)

    val state: StateFlow<VaultUiState> = combine(lock.unlocked, vault.items, selected, viewing, message) { open, items, picked, looking, msg ->
        if (!open) {
            VaultUiState(unlocked = false, message = msg)
        } else {
            val present = items.mapTo(HashSet()) { it.uuid }
            VaultUiState(
                unlocked = true,
                items = items,
                selected = picked.filterTo(HashSet()) { it in present },
                viewing = looking?.takeIf { it in present },
                message = msg,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, VaultUiState())

    /** The user passed the phone's lock. */
    fun unlockedByUser() = lock.unlock()

    fun toggle(uuid: String) = selected.update { if (uuid in it) it - uuid else it + uuid }

    fun selectAll() {
        selected.value = state.value.items.mapTo(HashSet()) { it.uuid }
    }

    fun clearSelection() {
        selected.value = emptySet()
    }

    fun open(uuid: String) {
        viewing.value = uuid
    }

    fun closeViewer() {
        viewing.value = null
    }

    /** Puts the selection (or the item being viewed) back in the gallery. */
    fun restore() {
        val uuids = target()
        if (uuids.isEmpty()) return
        selected.value = emptySet()
        writeScope.launchCatching(onError = { message.value = VaultMessage.Error }) {
            val restored = vault.restore(uuids)
            message.value = if (restored == 0) VaultMessage.Error else VaultMessage.Restored(restored, uuids.size)
        }
    }

    /** Deletes the selection (or the item being viewed) for good. The screen asks the user to confirm first. */
    fun deleteForever() {
        val uuids = target()
        if (uuids.isEmpty()) return
        selected.value = emptySet()
        writeScope.launchCatching(onError = { message.value = VaultMessage.Error }) { vault.deleteForever(uuids) }
    }

    fun messageShown() {
        message.value = null
    }

    fun pathOf(item: VaultItem): String = vault.pathOf(item)

    private fun target(): List<String> {
        val s = state.value
        return if (s.selected.isNotEmpty()) s.selected.toList() else listOfNotNull(s.viewing)
    }
}
