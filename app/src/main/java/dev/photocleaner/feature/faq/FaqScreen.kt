// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.faq

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.photocleaner.R
import dev.photocleaner.ui.common.BackTitleRow

private class FaqEntry(@StringRes val question: Int, @StringRes val answer: Int)

private val entries = listOf(
    FaqEntry(R.string.faq_q_google_photos, R.string.faq_a_google_photos),
    FaqEntry(R.string.faq_q_similar, R.string.faq_a_similar),
    FaqEntry(R.string.faq_q_ai, R.string.faq_a_ai),
    FaqEntry(R.string.faq_q_delete, R.string.faq_a_delete),
    FaqEntry(R.string.faq_q_vault, R.string.faq_a_vault),
)

/** Questions people ask often; a tap opens the answer under the question. */
@Composable
fun FaqScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        BackTitleRow(title = stringResource(R.string.faq_title), onBack = onBack)
        LazyColumn(Modifier.fillMaxWidth()) {
            items(entries, key = { it.question }) { entry ->
                var open by rememberSaveable(entry.question) { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(entry.question), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
                    }
                    if (open) {
                        Text(
                            text = stringResource(entry.answer),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
                HorizontalDivider()
            }
        }
    }
}
