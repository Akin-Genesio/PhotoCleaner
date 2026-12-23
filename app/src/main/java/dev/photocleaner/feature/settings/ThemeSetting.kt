// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.photocleaner.R
import dev.photocleaner.ui.theme.LocalDarkTheme

/** The switch in the settings, like the reminder's: dark colors on or off. It shows the colors in use, chosen or following the phone. */
@Composable
fun ThemeSetting(onChange: (Boolean) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.theme_title), style = MaterialTheme.typography.titleMedium)
            Switch(checked = LocalDarkTheme.current, onCheckedChange = onChange)
        }
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.theme_body), style = MaterialTheme.typography.bodyMedium)
    }
}
