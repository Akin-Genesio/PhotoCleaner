// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.similar

import androidx.compose.foundation.background
import dev.photocleaner.domain.model.SimilarKind
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.activity.compose.BackHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import dev.photocleaner.R
import dev.photocleaner.domain.model.SimilarGroup
import dev.photocleaner.ui.common.ActionSlot
import dev.photocleaner.ui.common.ActionSlotBar
import dev.photocleaner.ui.common.BackTitleRow
import dev.photocleaner.ui.common.ErrorState
import dev.photocleaner.ui.common.LoadingState
import dev.photocleaner.ui.common.Fmt
import dev.photocleaner.ui.common.SelectableThumbnail
import dev.photocleaner.ui.common.ThumbnailAction
import dev.photocleaner.ui.theme.TrashRed
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss")

/**
 * Bursts of similar photos under year, month and day headings. Each burst is a row to scroll sideways:
 * the sharpest shot carries "Melhor", the others start ticked for the trash. A tap on a photo opens the
 * burst in the viewer (to zoom and compare); the box in its corner ticks it.
 */
@Composable
fun SimilarScreen(
    kind: SimilarKind,
    onBack: () -> Unit,
    onOpenGroup: (ids: List<Long>, startId: Long) -> Unit,
    viewModel: SimilarViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    val message = state.message
    val text = when (message) {
        is SimilarMessage.Trashed -> pluralStringResource(R.plurals.similar_msg_trashed, message.count, message.count)
        SimilarMessage.Error -> stringResource(R.string.gallery_msg_error)
        null -> null
    }
    val undoLabel = stringResource(R.string.action_undo)
    LaunchedEffect(message) {
        if (message == null || text == null) return@LaunchedEffect
        val result = snackbar.showSnackbar(
            text,
            actionLabel = if (message is SimilarMessage.Trashed) undoLabel else null,
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.undoLast() else viewModel.messageShown()
    }

    val phase = state.phase
    if (phase is SimilarPhase.Hashing && !phase.started) {
        BackHandler(onBack = onBack)
        AnalysisWarning(onContinue = viewModel::startAnalysis, onBack = onBack)
    }

    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(Modifier.fillMaxSize()) {
            BackTitleRow(
                title = stringResource(if (kind == SimilarKind.Camera) R.string.similar_title_camera else R.string.similar_title_general),
                onBack = onBack,
            )
            when {
                phase is SimilarPhase.Hashing && !phase.started -> Box(Modifier.weight(1f).fillMaxWidth()) // the warning dialog is over it
                phase is SimilarPhase.Hashing -> HashingProgress(phase)
                phase == SimilarPhase.Loading -> LoadingState()
                phase == SimilarPhase.Failed -> ErrorState(stringResource(R.string.similar_error), onRetry = viewModel::load)
                state.groups.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.similar_empty), style = MaterialTheme.typography.bodyLarge)
                }
                else -> {
                    if (kind == SimilarKind.General) GeneralNote()
                    AnalysisLine(state)
                    GroupList(state, favorites, viewModel, onOpenGroup, Modifier.weight(1f))
                    SimilarBottomBar(state, onSelectSuggested = viewModel::toggleAll, onExclude = viewModel::excludeSelected)
                }
            }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
        )
    }
}

/** Before the photos are analysed: the wait, and that the result is an estimate that may be wrong. */
@Composable
private fun AnalysisWarning(onContinue: () -> Unit, onBack: () -> Unit) {
    AlertDialog(
        onDismissRequest = onBack,
        title = { Text(stringResource(R.string.similar_warning_title)) },
        text = { Text(stringResource(R.string.similar_warning_body)) },
        confirmButton = { TextButton(onClick = onContinue) { Text(stringResource(R.string.similar_warning_continue)) } },
        dismissButton = { TextButton(onClick = onBack) { Text(stringResource(R.string.similar_warning_back)) } },
    )
}

/** Progress of the long analysis. The screen stays on, since a locked phone would pause it. */
@Composable
private fun HashingProgress(phase: SimilarPhase.Hashing) {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.similar_hashing, Fmt.number(phase.done), Fmt.number(phase.total)),
            style = MaterialTheme.typography.titleMedium,
        )
        LinearProgressIndicator(
            progress = { phase.done.toFloat() / phase.total.coerceAtLeast(1) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        )
        Text(
            text = stringResource(R.string.similar_hashing_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * The two actions of the screen, fixed at the bottom where the thumb is: one tap ticks, in every group, all the photos but
 * the best (another unticks them), and the other deletes what is ticked, saying how many and how much space that frees.
 */
@Composable
private fun SimilarBottomBar(state: SimilarUiState, onSelectSuggested: () -> Unit, onExclude: () -> Unit) {
    val suggested = state.allMarkable
    val allTicked = suggested.isNotEmpty() && state.selected.containsAll(suggested)
    val count = state.selected.size
    Surface(tonalElevation = 3.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilledTonalButton(
                onClick = onSelectSuggested,
                enabled = suggested.isNotEmpty(),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text(stringResource(if (allTicked) R.string.similar_clear_all else R.string.similar_select_suggested), textAlign = TextAlign.Center) }
            Button(
                onClick = onExclude,
                enabled = count > 0,
                colors = ButtonDefaults.buttonColors(containerColor = TrashRed, contentColor = Color.White),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
                Text(
                    text = if (count > 0) stringResource(R.string.similar_delete_bar, Fmt.number(count), Fmt.size(state.selectedBytes)) else stringResource(R.string.similar_delete_none),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** The result of the general kind is an estimate from how the pictures look, so a line says so for good. */
@Composable
private fun GeneralNote() {
    Text(
        text = stringResource(R.string.similar_general_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
private fun AnalysisLine(state: SimilarUiState) {
    val line = when {
        state.analyzing -> stringResource(R.string.similar_analyzing, Fmt.number(state.analyzed), Fmt.number(state.totalGroups))
        state.analysisFailed -> stringResource(R.string.similar_analysis_failed)
        else -> return
    }
    Text(
        text = line,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
private fun GroupList(
    state: SimilarUiState,
    favorites: Set<Long>,
    viewModel: SimilarViewModel,
    onOpenGroup: (List<Long>, Long) -> Unit,
    modifier: Modifier,
) {
    val zone = remember { ZoneId.systemDefault() }
    LazyColumn(modifier = modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 16.dp)) {
        for (year in state.years) {
            item(key = "y-${year.year}") {
                Text(
                    text = year.year.toString(),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                )
            }
            for (month in year.months) {
                item(key = "m-${month.month}") {
                    Text(
                        text = Fmt.monthName(month.month),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    )
                }
                for (day in month.days) {
                    item(key = "d-${day.date}") {
                        Text(
                            text = Fmt.day(day.date),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                        )
                    }
                    for (group in day.groups) {
                        item(key = "g-${group.key}") {
                            GroupRow(group, state, favorites, viewModel, onOpenGroup, zone)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupRow(
    group: SimilarGroup,
    state: SimilarUiState,
    favorites: Set<Long>,
    viewModel: SimilarViewModel,
    onOpenGroup: (List<Long>, Long) -> Unit,
    zone: ZoneId,
) {
    val ids = remember(group) { group.items.map { it.id } }
    val ticked = group.items.count { it.id in state.selected }
    val time = remember(group) { timeFormat.format(Instant.ofEpochMilli(group.items.first().dateTakenMillis).atZone(zone)) }
    val best = state.best[group.key]

    Column(Modifier.padding(top = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.similar_group_header, group.items.size, time),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            // Only once the burst has been analysed is there a best photo to keep.
            FilledTonalButton(onClick = { viewModel.keepBest(group.key) }, enabled = best != null) {
                Text(stringResource(R.string.similar_keep_best))
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(group.items, key = { _, item -> item.id }) { index, item ->
                Box(Modifier.width(132.dp)) {
                    SelectableThumbnail(
                        type = item.type,
                        id = item.id,
                        description = stringResource(R.string.similar_photo_description, index + 1, group.items.size),
                        decision = state.decisions[item.id],
                        sizePx = 400,
                        favorite = item.id in favorites,
                        onFavorite = { viewModel.toggleFavorite(item.id) },
                        action = ThumbnailAction.OpenOrTick(
                            selected = item.id in state.selected,
                            onOpen = { onOpenGroup(ids, item.id) },
                            onToggle = { viewModel.toggle(item.id) },
                        ),
                    )
                    if (item.id == best) {
                        Text(
                            text = stringResource(R.string.similar_best),
                            style = MaterialTheme.typography.labelMedium,
                            color = androidx.compose.ui.graphics.Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                                .background(dev.photocleaner.ui.theme.KeepGreen, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}
