// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.trash

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.photocleaner.R
import dev.photocleaner.ui.common.Fmt
import dev.photocleaner.ui.theme.TrashRed

@Composable
internal fun ActionBar(
    selectedCount: Int,
    enabled: Boolean,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val count = Fmt.number(selectedCount)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FilledTonalButton(onClick = onRestore, enabled = enabled, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
            Text(
                if (selectedCount == 0) {
                    stringResource(R.string.trash_restore_all)
                } else {
                    stringResource(R.string.trash_restore_selected, count)
                },
            )
        }
        Button(
            onClick = onDelete,
            enabled = enabled,
            colors = ButtonDefaults.buttonColors(containerColor = TrashRed, contentColor = Color.White),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        ) {
            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text(
                if (selectedCount == 0) {
                    stringResource(R.string.trash_delete_all)
                } else {
                    stringResource(R.string.trash_delete_selected, count)
                },
            )
        }
    }
}
