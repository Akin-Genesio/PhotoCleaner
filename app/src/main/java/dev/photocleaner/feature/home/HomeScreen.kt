// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import dev.photocleaner.ui.common.AlbumCover
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import dev.photocleaner.feature.settings.openAccessSettings
import dev.photocleaner.feature.reminder.ReminderPrompt
import dev.photocleaner.feature.reminder.ReminderViewModel
import dev.photocleaner.feature.settings.AccessViewModel
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.photocleaner.R
import dev.photocleaner.domain.model.GalleryStats
import dev.photocleaner.debug.DebugTools
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.ReviewerStatus
import dev.photocleaner.ui.common.reviewerLevelName
import dev.photocleaner.domain.model.SimilarKind
import dev.photocleaner.ui.common.ErrorState
import dev.photocleaner.ui.common.LoadingState
import dev.photocleaner.ui.common.Fmt
import dev.photocleaner.ui.common.label
import dev.photocleaner.ui.common.statLine
import dev.photocleaner.feature.stats.GalleryStatsViewModel
import dev.photocleaner.feature.stats.StatsUiState
import dev.photocleaner.ui.common.TrashShortcut
import dev.photocleaner.ui.common.title

/** First screen: the user picks what to review, or opens the trash. */
@Composable
fun HomeScreen(
    onOpen: (MediaFilter) -> Unit,
    onOpenMonths: () -> Unit,
    onOpenSimilar: (SimilarKind) -> Unit,
    onOpenNonPhotos: () -> Unit,
    onOpenReviewed: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPhotoOfTheDay: () -> Unit,
    onOpenVault: () -> Unit,
    viewModel: GalleryStatsViewModel,
    trashBadge: TrashBadgeViewModel,
    access: AccessViewModel,
    reminder: ReminderViewModel,
) {
    // Fires on first show and every time the user comes back from a review.
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val trashCount by trashBadge.count.collectAsStateWithLifecycle()
    AccessPrompt(access)
    ReminderPrompt(reminder)

    when (val s = state) {
        StatsUiState.Loading -> LoadingState()
        StatsUiState.Error -> ErrorState(stringResource(R.string.stats_error), onRetry = viewModel::refresh)
        is StatsUiState.Ready -> HomeContent(s.stats, s.reviewer, trashCount, onOpen, onOpenMonths, onOpenSimilar, onOpenNonPhotos, onOpenReviewed, onOpenTrash, onOpenSettings, onOpenPhotoOfTheDay, onOpenVault)
    }
}

@Composable
private fun HomeContent(
    stats: GalleryStats,
    reviewer: ReviewerStatus,
    trashCount: Int,
    onOpen: (MediaFilter) -> Unit,
    onOpenMonths: () -> Unit,
    onOpenSimilar: (SimilarKind) -> Unit,
    onOpenNonPhotos: () -> Unit,
    onOpenReviewed: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPhotoOfTheDay: () -> Unit,
    onOpenVault: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            // The app's name on the left and, in the same line, the reviewer's level on the right.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.reviewer_level_short, reviewerLevelName(reviewer.level)),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_title),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.home_settings))
                }
                TrashShortcut(count = trashCount, onClick = onOpenTrash)
            }
            Spacer(Modifier.height(8.dp))
        }
        item {
            HomeButton(
                title = stringResource(R.string.home_all),
                subtitle = statLine(stats.all),
                emphasized = true,
                onClick = { onOpen(MediaFilter.All) },
            )
        }
        item {
            val months = stats.months.size
            HomeButton(
                title = stringResource(R.string.home_months),
                subtitle = pluralStringResource(R.plurals.months_count, months, months),
                onClick = onOpenMonths,
            )
        }
        if (stats.similarCamera.groups > 0) {
            item {
                HomeButton(
                    title = stringResource(R.string.home_similar_camera),
                    subtitle = pluralStringResource(
                        R.plurals.similar_count,
                        stats.similarCamera.groups,
                        Fmt.number(stats.similarCamera.groups),
                        Fmt.number(stats.similarCamera.photos),
                    ),
                    onClick = { onOpenSimilar(SimilarKind.Camera) },
                )
            }
        }
        val general = stats.similarGeneral
        if (general.candidates > 0) {
            item {
                HomeButton(
                    title = stringResource(R.string.home_similar_general),
                    subtitle = when {
                        general.complete -> pluralStringResource(
                            R.plurals.similar_count,
                            general.groups.groups,
                            Fmt.number(general.groups.groups),
                            Fmt.number(general.groups.photos),
                        )
                        general.analyzed == 0 -> pluralStringResource(R.plurals.similar_general_to_analyze, general.candidates, Fmt.number(general.candidates))
                        else -> stringResource(R.string.similar_general_progress, Fmt.number(general.analyzed), Fmt.number(general.candidates))
                    },
                    onClick = { onOpenSimilar(SimilarKind.General) },
                )
            }
        }
        item {
            HomeButton(
                title = stringResource(R.string.home_nonphoto),
                subtitle = stringResource(R.string.home_nonphoto_sub),
                onClick = onOpenNonPhotos,
            )
        }
        if (stats.kept > 0) {
            item {
                HomeButton(
                    title = stringResource(R.string.home_reviewed),
                    subtitle = pluralStringResource(R.plurals.gallery_count, stats.kept, Fmt.number(stats.kept)),
                    onClick = onOpenReviewed,
                )
            }
        }
        if (stats.favorites.total > 0) {
            item {
                HomeButton(
                    title = stringResource(R.string.home_favorites),
                    subtitle = statLine(stats.favorites),
                    onClick = { onOpen(MediaFilter.Favorites) },
                )
            }
        }
        item {
            HomeButton(
                title = stringResource(R.string.home_vault),
                subtitle = stringResource(R.string.home_vault_subtitle),
                onClick = onOpenVault,
            )
        }
        item {
            HomeButton(
                title = stringResource(R.string.home_photo_of_the_day),
                subtitle = stringResource(R.string.home_photo_of_the_day_subtitle),
                onClick = onOpenPhotoOfTheDay,
            )
        }
        if (stats.albums.isNotEmpty()) {
            item {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.home_albums),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(stats.albums, key = { "album-${it.name.lowercase()}" }) { album ->
                HomeButton(
                    title = album.name,
                    subtitle = statLine(album.total, album.pending),
                    leading = { AlbumCover(album.cover, description = stringResource(R.string.album_cover_description, album.name)) },
                    onClick = { onOpen(MediaFilter.InAlbum(album.name)) },
                )
            }
        }
        if (stats.categories.isNotEmpty()) {
            item {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.home_categories),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(stats.categories.entries.toList(), key = { it.key }) { (category, stat) ->
                HomeButton(
                    title = category.label(),
                    subtitle = statLine(stat),
                    onClick = { onOpen(MediaFilter.InCategory(category)) },
                )
            }
        }
        // Empty in release builds.
        item { DebugTools(Modifier.padding(top = 16.dp)) }
    }
}

@Composable
private fun HomeButton(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    emphasized: Boolean = false,
    /** A picture at the start of the button, for the albums' covers. */
    leading: (@Composable () -> Unit)? = null,
) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = if (emphasized) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}

/**
 * The app's own explanation of the media-management access, shown once. "Permitir" opens the system's screen for
 * it; either answer is remembered, so the dialog does not come back (the settings screen stays available).
 */
@Composable
private fun AccessPrompt(access: AccessViewModel) {
    LifecycleResumeEffect(access) {
        access.refresh() // the user may have just granted it in the system's settings
        onPauseOrDispose { }
    }
    val state by access.state.collectAsStateWithLifecycle()
    if (!state.showPrompt) return
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = access::promptAnswered,
        title = { Text(stringResource(R.string.access_prompt_title)) },
        text = { Text(stringResource(R.string.access_body)) },
        confirmButton = {
            TextButton(onClick = {
                access.promptAnswered()
                openAccessSettings(context)
            }) { Text(stringResource(R.string.access_allow)) }
        },
        dismissButton = { TextButton(onClick = access::promptAnswered) { Text(stringResource(R.string.access_not_now)) } },
    )
}
