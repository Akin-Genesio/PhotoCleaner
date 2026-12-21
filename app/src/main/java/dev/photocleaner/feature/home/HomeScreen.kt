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
    onOpenExplore: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenSettings: () -> Unit,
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
        is StatsUiState.Ready -> HomeContent(s.stats, s.reviewer, trashCount, onOpen, onOpenMonths, onOpenSimilar, onOpenNonPhotos, onOpenExplore, onOpenTrash, onOpenSettings)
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
    onOpenExplore: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenSettings: () -> Unit,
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
        }
        item { ReviewHero(pending = stats.all.pending, total = stats.all.total, onReview = { onOpen(MediaFilter.All) }) }

        val burst = stats.similarCamera
        val general = stats.similarGeneral
        item { SectionTitle(stringResource(R.string.home_suggestions)) }
        if (burst.groups > 0 || general.candidates > 0) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (burst.groups > 0) {
                        SuggestionTile(
                            title = stringResource(R.string.home_similar_camera),
                            number = Fmt.number(burst.groups),
                            caption = pluralStringResource(R.plurals.home_tile_groups, burst.photos, Fmt.number(burst.photos)),
                            onClick = { onOpenSimilar(SimilarKind.Camera) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (general.candidates > 0) {
                        SuggestionTile(
                            title = stringResource(R.string.home_similar_general),
                            number = Fmt.number(if (general.complete) general.groups.groups else general.candidates - general.analyzed),
                            caption = if (general.complete) {
                                pluralStringResource(R.plurals.home_tile_groups, general.groups.photos, Fmt.number(general.groups.photos))
                            } else {
                                stringResource(R.string.home_tile_to_analyze)
                            },
                            onClick = { onOpenSimilar(SimilarKind.General) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        item {
            SuggestionTile(
                title = stringResource(R.string.home_nonphoto),
                number = "Aa",
                caption = stringResource(R.string.home_nonphoto_sub),
                onClick = onOpenNonPhotos,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        item { SectionTitle(stringResource(R.string.home_explore)) }
        item {
            val months = stats.months.size
            ListRow(
                title = stringResource(R.string.home_months),
                subtitle = pluralStringResource(R.plurals.months_count, months, months),
                onClick = onOpenMonths,
            )
        }
        if (stats.favorites.total > 0) {
            item {
                ListRow(
                    title = stringResource(R.string.home_favorites),
                    subtitle = statLine(stats.favorites),
                    onClick = { onOpen(MediaFilter.Favorites) },
                )
            }
        }
        item {
            ListRow(
                title = stringResource(R.string.home_explore_more),
                subtitle = stringResource(R.string.home_explore_more_sub),
                onClick = onOpenExplore,
            )
        }
        // Empty in release builds.
        item { DebugTools(Modifier.padding(top = 16.dp)) }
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
