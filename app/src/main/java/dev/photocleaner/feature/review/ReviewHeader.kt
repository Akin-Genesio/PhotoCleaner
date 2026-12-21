// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.photocleaner.R
import dev.photocleaner.ui.common.Fmt
import dev.photocleaner.ui.theme.KeepGreen
import dev.photocleaner.ui.theme.TrashRed

/**
 * "2 / 11,454" with the space freed so far beside it, and a bar; and the warning when a decision could not be saved. The
 * count and the space are the reward of the review, so they are readable, not a footnote.
 */
@Composable
internal fun ReviewProgress(reviewed: Int, total: Int, freedBytes: Long, saveFailed: Boolean) {
    val description = stringResource(R.string.review_progress, Fmt.number(reviewed), Fmt.number(total))
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .semantics(mergeDescendants = true) { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.review_counter, Fmt.number(reviewed), Fmt.number(total)),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (freedBytes > 0) {
                Text(
                    text = stringResource(R.string.review_freed, Fmt.size(freedBytes)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        LinearProgressIndicator(
            progress = { reviewed.toFloat() / total },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(6.dp),
            strokeCap = StrokeCap.Round,
        )
        if (saveFailed) {
            Text(
                text = stringResource(R.string.review_save_failed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
internal fun CounterPair(kept: Int, trashed: Int) {
    Row(
        modifier = Modifier.padding(end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Counter(count = kept, color = KeepGreen, icon = Icons.Default.Check)
        Counter(count = trashed, color = TrashRed, icon = Icons.Default.Close)
    }
}

@Composable
private fun Counter(
    count: Int,
    color: Color,
    icon: ImageVector,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Text(text = Fmt.number(count), color = color, style = MaterialTheme.typography.titleMedium)
    }
}
