// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.settings

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.photocleaner.R
import dev.photocleaner.feature.reminder.ReminderSetting
import dev.photocleaner.feature.reminder.ReminderViewModel
import dev.photocleaner.platform.manageMediaSettingsIntent
import dev.photocleaner.ui.common.BackTitleRow

/** The one setting there is: the media-management access, so the user can grant it or take it back. */
@Composable
fun SettingsScreen(onBack: () -> Unit, viewModel: AccessViewModel, reminder: ReminderViewModel, onOpenFaq: () -> Unit, onOpenAbout: () -> Unit) {
    // The grant happens in the system's settings; read it again when the user comes back.
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        BackTitleRow(title = stringResource(R.string.settings_title), onBack = onBack)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.access_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.access_body), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(if (state.granted) R.string.access_on else R.string.access_off),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            if (state.available) {
                Spacer(Modifier.height(12.dp))
                Button(onClick = { openAccessSettings(context) }) { Text(stringResource(R.string.access_open_settings)) }
            }
            Spacer(Modifier.height(24.dp))
            ReminderSetting(reminder)
            Spacer(Modifier.height(24.dp))
            TextButton(onClick = onOpenFaq) { Text(stringResource(R.string.settings_faq)) }
            TextButton(onClick = onOpenAbout) { Text(stringResource(R.string.settings_about)) }
        }
    }
}

/** Opens the system screen of the access; a phone without it simply does nothing. */
internal fun openAccessSettings(context: android.content.Context) {
    val intent = manageMediaSettingsIntent(context) ?: return
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        // No such screen on this phone: nothing to open.
    }
}
