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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import dev.photocleaner.ui.theme.KeepGreen
import dev.photocleaner.R
import dev.photocleaner.feature.reminder.ReminderSetting
import dev.photocleaner.feature.reminder.ReminderViewModel
import dev.photocleaner.platform.manageMediaSettingsIntent
import dev.photocleaner.ui.common.BackTitleRow

/** The one setting there is: the media-management access, so the user can grant it or take it back. */
@Composable
fun SettingsScreen(onBack: () -> Unit, viewModel: AccessViewModel, reminder: ReminderViewModel, onDarkChange: (Boolean) -> Unit, onOpenFaq: () -> Unit, onOpenAbout: () -> Unit) {
    // The grant happens in the system's settings; read it again when the user comes back.
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())) {
        BackTitleRow(title = stringResource(R.string.settings_title), onBack = onBack)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            AccessCard(granted = state.granted, available = state.available, onOpen = { openAccessSettings(context) })
            Spacer(Modifier.height(16.dp))
            ReminderSetting(reminder)
            Spacer(Modifier.height(8.dp))
            ThemeSetting(onDarkChange)
            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.settings_help),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            SettingsLink(stringResource(R.string.settings_faq), onOpenFaq)
            Spacer(Modifier.height(8.dp))
            SettingsLink(stringResource(R.string.settings_about), onOpenAbout)
        }
    }
}

/** The status first (a badge), then two short lines saying what it means, and the way to change it. */
@Composable
private fun AccessCard(granted: Boolean, available: Boolean, onOpen: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.access_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Surface(
                color = if (granted) KeepGreen else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (granted) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                shape = CircleShape,
            ) {
                Text(
                    text = stringResource(if (granted) R.string.access_status_on else R.string.access_status_off),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(if (granted) R.string.access_summary_on else R.string.access_summary_off),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (available) {
                Spacer(Modifier.height(12.dp))
                Button(onClick = onOpen, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.access_open_settings)) }
            }
        }
    }
}

/** A help link as a whole row, 56 dp tall, with a chevron: it looks and works like a button. */
@Composable
private fun SettingsLink(title: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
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
