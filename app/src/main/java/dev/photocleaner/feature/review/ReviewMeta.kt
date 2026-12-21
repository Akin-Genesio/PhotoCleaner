// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.photocleaner.R
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.ui.common.Fmt
import java.time.Instant
import java.time.ZoneId

/**
 * What the user needs to decide without opening the photo: when it was taken, how big it is, where it came from and
 * whether there are shots of the same moment. The line keeps its height when there is no folder or no similar shots, so
 * the buttons below never jump from one photo to the next.
 */
@Composable
internal fun ReviewMeta(item: MediaItem, similar: Int, modifier: Modifier = Modifier) {
    val date = remember(item.id) { Fmt.shortDate(Instant.ofEpochMilli(item.dateTakenMillis).atZone(ZoneId.systemDefault()).toLocalDate()) }
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(text = "$date · ${Fmt.size(item.sizeBytes)}", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp).padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            if (similar > 0) {
                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer) {
                    Text(
                        text = pluralStringResource(R.plurals.review_similar, similar, similar),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            // The folder is always at the right edge, with or without the chip.
            Spacer(Modifier.weight(1f))
            item.bucketName?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
        }
    }
}
