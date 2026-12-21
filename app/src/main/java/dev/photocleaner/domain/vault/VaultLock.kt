// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.vault

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** How long the app may be out of sight before the vault asks for the phone's lock again. */
const val VAULT_RELOCK_MILLIS = 30_000L

/**
 * Whether the vault is open. It opens when the user passes the phone's lock, and closes when the app has been out of
 * sight for more than [timeoutMillis] (a quick look at another app does not close it) or the process ends.
 *
 * @param now the clock, in milliseconds; injected so a test does not wait.
 */
class VaultLock(
    private val now: () -> Long = System::currentTimeMillis,
    private val timeoutMillis: Long = VAULT_RELOCK_MILLIS,
) {
    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked

    private var leftAt: Long? = null

    fun unlock() {
        leftAt = null
        _unlocked.value = true
    }

    /** The app went out of sight. */
    fun onLeft() {
        if (_unlocked.value) leftAt = now()
    }

    /** The app is back in sight: closes the vault when it was away longer than the timeout. */
    fun onReturned() {
        val left = leftAt ?: return
        leftAt = null
        if (now() - left > timeoutMillis) _unlocked.value = false
    }

    fun lock() {
        leftAt = null
        _unlocked.value = false
    }
}
