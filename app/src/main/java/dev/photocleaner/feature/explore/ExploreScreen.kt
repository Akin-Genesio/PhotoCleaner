// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.photocleaner.R
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.feature.home.ListRow
import dev.photocleaner.feature.home.SectionTitle
import dev.photocleaner.feature.stats.GalleryStatsViewModel
import dev.photocleaner.feature.stats.StatsUiState
import dev.photocleaner.ui.common.AlbumCover
import dev.photocleaner.ui.common.BackTitleRow
import dev.photocleaner.ui.common.ErrorState
import dev.photocleaner.ui.common.LoadingState
import dev.photocleaner.ui.common.Fmt
import dev.photocleaner.ui.common.label
import dev.photocleaner.ui.common.statLine

/**
 * Everything the home no longer lists: the albums, the categories (each with a bar of how much was reviewed), the items kept,
 * the vault and the photo of the day.
 */
@Composable
fun ExploreScreen(
    onBack: () -> Unit,
    onOpen: (MediaFilter) -> Unit,
    onOpenReviewed: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenPhotoOfTheDay: () -> Unit,
    onNewAlbum: () -> Unit,
    viewModel: GalleryStatsViewModel,
) {
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        BackTitleRow(title = stringResource(R.string.explore_title), onBack = onBack)
        when (val s = state) {
            StatsUiState.Loading -> LoadingState()
            StatsUiState.Error -> ErrorState(stringResource(R.string.stats_error), onRetry = viewModel::refresh)
            is StatsUiState.Ready -> {
                val stats = s.stats
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item { SectionTitle(stringResource(R.string.home_albums)) }
                    item {
                        // An album starts from photos: pick them in the gallery, then tap Album.
                        ListRow(
                            title = stringResource(R.string.explore_new_album),
                            subtitle = stringResource(R.string.explore_new_album_hint),
                            onClick = onNewAlbum,
                        )
                    }
                    if (stats.albums.isNotEmpty()) {
                        items(stats.albums, key = { "album-${it.name.lowercase()}" }) { album ->
                            ListRow(
                                title = album.name,
                                subtitle = statLine(album.total, album.pending),
                                onClick = { onOpen(MediaFilter.InAlbum(album.name)) },
                                leading = { AlbumCover(album.cover, description = stringResource(R.string.album_cover_description, album.name)) },
                                reviewedFraction = reviewedFraction(album.total, album.pending),
                            )
                        }
                    }
                    if (stats.categories.isNotEmpty()) {
                        item { SectionTitle(stringResource(R.string.home_categories)) }
                        items(stats.categories.entries.toList(), key = { it.key }) { (category, stat) ->
                            ListRow(
                                title = category.label(),
                                subtitle = statLine(stat),
                                onClick = { onOpen(MediaFilter.InCategory(category)) },
                                reviewedFraction = reviewedFraction(stat.total, stat.pending),
                            )
                        }
                    }
                    item { SectionTitle(stringResource(R.string.explore_more)) }
                    if (stats.kept > 0) {
                        item {
                            ListRow(
                                title = stringResource(R.string.home_reviewed),
                                subtitle = pluralStringResource(R.plurals.gallery_count, stats.kept, Fmt.number(stats.kept)),
                                onClick = onOpenReviewed,
                            )
                        }
                    }
                    item {
                        ListRow(
                            title = stringResource(R.string.home_vault),
                            subtitle = stringResource(R.string.home_vault_subtitle),
                            onClick = onOpenVault,
                        )
                    }
                    item {
                        ListRow(
                            title = stringResource(R.string.home_photo_of_the_day),
                            subtitle = stringResource(R.string.home_photo_of_the_day_subtitle),
                            onClick = onOpenPhotoOfTheDay,
                        )
                    }
                }
            }
        }
    }
}

/** How much of something is reviewed, 0 to 1; a bar that is full once nothing is left. */
internal fun reviewedFraction(total: Int, pending: Int): Float = if (total == 0) 0f else (total - pending).toFloat() / total
