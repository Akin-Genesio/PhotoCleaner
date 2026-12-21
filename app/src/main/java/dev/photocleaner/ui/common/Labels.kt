// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.photocleaner.R
import dev.photocleaner.domain.model.Stat
import dev.photocleaner.domain.model.Category
import dev.photocleaner.domain.model.MediaFilter

@Composable
fun Category.label(): String = stringResource(
    when (this) {
        Category.Camera -> R.string.category_camera
        Category.WhatsApp -> R.string.category_whatsapp
        Category.Instagram -> R.string.category_instagram
        Category.Screenshots -> R.string.category_screenshots
        Category.Downloads -> R.string.category_downloads
        Category.Videos -> R.string.category_videos
    },
)

/** Name of what is being reviewed, shown at the top of the review screen. */
@Composable
fun MediaFilter.title(): String = when (this) {
    MediaFilter.All -> stringResource(R.string.home_all)
    is MediaFilter.InCategory -> category.label()
    is MediaFilter.Month -> Fmt.monthYear(month)
    MediaFilter.Favorites -> stringResource(R.string.home_favorites)
    is MediaFilter.InAlbum -> name
}

/** "11.451 fotos · 11.431 por revisar", or "... · tudo revisado" once nothing is left. */
@Composable
fun statLine(total: Int, pending: Int): String =
    if (pending == 0) {
        stringResource(R.string.stat_done, Fmt.number(total))
    } else {
        stringResource(R.string.stat_pending, Fmt.number(total), Fmt.number(pending))
    }

@Composable
fun statLine(stat: Stat): String = statLine(stat.total, stat.pending)
