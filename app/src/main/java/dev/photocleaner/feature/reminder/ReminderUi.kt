// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.reminder

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.photocleaner.R

/** Asks Android for the notification permission (needed from Android 13), then tells [onResult] whether it is granted. */
@Composable
private fun rememberNotificationPermissionRequest(onResult: () -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onResult() }
    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) else onResult()
    }
}

/** The first-run question, shown on the Home until answered: turn the reminder on (and ask for the permission) or not. */
@Composable
fun ReminderPrompt(viewModel: ReminderViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val askPermission = rememberNotificationPermissionRequest(viewModel::refresh)
    if (!state.promptDue) return
    AlertDialog(
        onDismissRequest = { viewModel.answerPrompt(accept = false) },
        title = { Text(stringResource(R.string.reminder_prompt_title)) },
        text = { Text(stringResource(R.string.reminder_prompt_body)) },
        confirmButton = {
            TextButton(onClick = {
                viewModel.answerPrompt(accept = true)
                askPermission()
            }) { Text(stringResource(R.string.reminder_enable)) }
        },
        dismissButton = { TextButton(onClick = { viewModel.answerPrompt(accept = false) }) { Text(stringResource(R.string.reminder_not_now)) } },
    )
}

/** The switch in the settings: what the reminder does, on or off, and a way out when Android blocks the notifications. */
@Composable
fun ReminderSetting(viewModel: ReminderViewModel) {
    // The user may have allowed the notifications in the system's settings; read it again when coming back.
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val askPermission = rememberNotificationPermissionRequest(viewModel::refresh)
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.reminder_title), style = MaterialTheme.typography.titleMedium)
            Switch(
                checked = state.enabled,
                onCheckedChange = { on ->
                    viewModel.setEnabled(on)
                    if (on && !state.allowed) askPermission()
                },
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.reminder_body), style = MaterialTheme.typography.bodyMedium)
        if (state.blocked) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.reminder_blocked), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = { openNotificationSettings(context) }) { Text(stringResource(R.string.reminder_open_settings)) }
        }
    }
}

private fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }
}
