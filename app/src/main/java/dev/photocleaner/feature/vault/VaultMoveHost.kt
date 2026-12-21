// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.vault

import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.photocleaner.R
import dev.photocleaner.platform.WriteRequestEffect

/** The activity a composable runs in, as the fragment activity the phone's lock prompt needs. */
internal tailrec fun Context.fragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.fragmentActivity()
    else -> null
}

/**
 * The one place that shows what moving to the vault needs: the first-time notice, the phone's lock prompt, the
 * system's confirmation for deleting the originals, and the result.
 */
@Composable
fun VaultMoveHost(viewModel: VaultMoveViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    WriteRequestEffect(viewModel.writes)

    state.confirmation?.let { confirmation ->
        val more = confirmation.count - confirmation.names.size
        AlertDialog(
            onDismissRequest = viewModel::cancel,
            title = { Text(pluralStringResource(R.plurals.vault_confirm_title, confirmation.count, confirmation.count)) },
            text = {
                Text(
                    confirmation.names.joinToString("\n") + (if (more > 0) "\n" + stringResource(R.string.vault_confirm_more, more) else "") +
                        "\n\n" + stringResource(R.string.vault_confirm_body),
                )
            },
            confirmButton = { TextButton(onClick = viewModel::confirm) { Text(stringResource(R.string.vault_confirm_ok)) } },
            dismissButton = { TextButton(onClick = viewModel::cancel) { Text(stringResource(R.string.vault_cancel)) } },
        )
    }

    if (state.needsNotice) {
        AlertDialog(
            onDismissRequest = viewModel::cancel,
            title = { Text(stringResource(R.string.vault_notice_title)) },
            text = { Text(stringResource(R.string.vault_notice_body)) },
            confirmButton = { TextButton(onClick = viewModel::acceptNotice) { Text(stringResource(R.string.vault_notice_ok)) } },
            dismissButton = { TextButton(onClick = viewModel::cancel) { Text(stringResource(R.string.vault_cancel)) } },
        )
    }

    val authenticate = rememberVaultAuth()
    LaunchedEffect(state.needsAuth) {
        if (state.needsAuth) authenticate(viewModel::authenticated, viewModel::cancel)
    }

    val message = state.message
    val text = when (message) {
        is VaultMoveMessage.Moved -> stringResource(R.string.vault_moved, message.count, message.asked)
        VaultMoveMessage.NoScreenLock -> stringResource(R.string.vault_no_screen_lock)
        VaultMoveMessage.Failed -> stringResource(R.string.vault_move_failed)
        null -> null
    }
    LaunchedEffect(message) {
        if (text != null) {
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
            viewModel.messageShown()
        }
    }
}
