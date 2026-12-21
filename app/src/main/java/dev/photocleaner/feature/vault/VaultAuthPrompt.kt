// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.vault

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.photocleaner.R
import dev.photocleaner.platform.VaultAuth

/**
 * Asking for the phone's lock, for any screen that opens the vault: the words of the prompt, the activity it needs and
 * the guard against asking twice at once all live here. The returned function runs exactly one of its two callbacks
 * (nothing at all when a prompt is already up).
 */
@Composable
fun rememberVaultAuth(): (onSuccess: () -> Unit, onFailure: () -> Unit) -> Unit {
    val context = LocalContext.current
    val title = stringResource(R.string.vault_auth_title)
    val subtitle = stringResource(R.string.vault_auth_subtitle)
    var asking by remember { mutableStateOf(false) }
    return { onSuccess, onFailure ->
        val activity = context.fragmentActivity()
        when {
            activity == null -> onFailure()
            asking -> Unit
            else -> {
                asking = true
                VaultAuth.authenticate(
                    activity, title, subtitle,
                    onSuccess = {
                        asking = false
                        onSuccess()
                    },
                    onFailure = {
                        asking = false
                        onFailure()
                    },
                )
            }
        }
    }
}
