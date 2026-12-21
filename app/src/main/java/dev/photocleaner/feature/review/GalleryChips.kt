// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.photocleaner.R
import dev.photocleaner.domain.model.Category
import dev.photocleaner.domain.model.MediaFilter

/** What the Gallery tab can narrow the grid to: it helps find what to clean up in a gallery of thousands. */
enum class GalleryChip(val filter: MediaFilter, val label: Int) {
    All(MediaFilter.All, R.string.chip_all),
    Videos(MediaFilter.InCategory(Category.Videos), R.string.chip_videos),
    Screenshots(MediaFilter.InCategory(Category.Screenshots), R.string.chip_screenshots),
    Favorites(MediaFilter.Favorites, R.string.chip_favorites),
}

@Composable
fun GalleryChips(selected: GalleryChip, onSelect: (GalleryChip) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (chip in GalleryChip.entries) {
            FilterChip(selected = chip == selected, onClick = { onSelect(chip) }, label = { Text(stringResource(chip.label)) })
        }
    }
}
