// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.photocleaner.R
import dev.photocleaner.ui.common.Fmt
import dev.photocleaner.ui.theme.KeepGreen

/**
 * The big card of the home: how much is left to review, how far the review has got, and the button to start. It says where to
 * begin, which a list of equal buttons did not.
 */
@Composable
internal fun ReviewHero(pending: Int, total: Int, onReview: () -> Unit, modifier: Modifier = Modifier) {
    val reviewed = (total - pending).coerceAtLeast(0)
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    Surface(
        color = MaterialTheme.colorScheme.primary,
        contentColor = onPrimary,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            if (pending > 0) {
                Text(
                    text = Fmt.number(pending),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(text = stringResource(R.string.home_hero_label), style = MaterialTheme.typography.bodyLarge)
            } else {
                Text(text = stringResource(R.string.home_hero_done), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(14.dp))
            LinearProgressIndicator(
                progress = { if (total == 0) 0f else reviewed.toFloat() / total },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = onPrimary,
                trackColor = onPrimary.copy(alpha = 0.3f),
            )
            Text(
                text = stringResource(R.string.home_hero_progress, Fmt.number(reviewed), Fmt.number(total)),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (pending > 0) {
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onReview,
                    colors = ButtonDefaults.buttonColors(containerColor = onPrimary, contentColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.home_hero_action), style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}

/** A cleaning suggestion: what it is, how big the problem is (a number, the first thing the eye reads) and a short line. */
@Composable
internal fun SuggestionTile(title: String, number: String, caption: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.heightIn(min = 120.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = number,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(text = caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * One line of a list of places to go: a title, a line under it, a chevron, and optionally a picture at the start and a bar
 * for how much of it was reviewed. At least 56 dp tall.
 */
@Composable
internal fun ListRow(
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    reviewedFraction: Float? = null,
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                if (subtitle != null) Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (reviewedFraction != null) {
                    LinearProgressIndicator(
                        progress = { reviewedFraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(4.dp).clip(MaterialTheme.shapes.extraSmall),
                        color = KeepGreen,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = 12.dp, bottom = 2.dp),
    )
}
