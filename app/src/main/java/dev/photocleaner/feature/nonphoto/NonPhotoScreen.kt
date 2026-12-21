// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.nonphoto

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.photocleaner.R
import dev.photocleaner.domain.model.NonPhotoKind
import dev.photocleaner.ui.common.ActionSlot
import dev.photocleaner.ui.common.ActionSlotBar
import dev.photocleaner.ui.common.BackTitleRow
import dev.photocleaner.ui.common.ErrorState
import dev.photocleaner.ui.common.Fmt
import dev.photocleaner.ui.common.LoadingState
import dev.photocleaner.ui.common.SelectableThumbnail
import dev.photocleaner.ui.common.ThumbnailAction
import dev.photocleaner.ui.theme.TrashRed

/**
 * Pictures that are not photographs, in a grid: a tap opens the picture to look at it (swiping through the ones shown),
 * the circle in its corner ticks it for the trash. Chips narrow the list to screenshots, pictures with text or drawings.
 */
@Composable
fun NonPhotoScreen(
    onBack: () -> Unit,
    onOpen: (ids: List<Long>, startId: Long) -> Unit,
    viewModel: NonPhotoViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    val message = state.message
    val text = when (message) {
        is NonPhotoMessage.Trashed -> pluralStringResource(R.plurals.nonphoto_msg_trashed, message.count, Fmt.number(message.count))
        NonPhotoMessage.Error -> stringResource(R.string.gallery_msg_error)
        null -> null
    }
    val undoLabel = stringResource(R.string.action_undo)
    LaunchedEffect(message) {
        if (message == null || text == null) return@LaunchedEffect
        val result = snackbar.showSnackbar(
            text,
            actionLabel = if (message is NonPhotoMessage.Trashed) undoLabel else null,
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.undoLast() else viewModel.messageShown()
    }

    val phase = state.phase
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(Modifier.fillMaxSize()) {
            BackTitleRow(title = stringResource(R.string.nonphoto_title), onBack = onBack)
            when {
                phase is NonPhotoPhase.Analyzing -> FirstAnalysis(phase)
                phase == NonPhotoPhase.Loading -> LoadingState()
                phase == NonPhotoPhase.Failed -> ErrorState(stringResource(R.string.nonphoto_error), onRetry = viewModel::load)
                state.entries.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.nonphoto_empty), style = MaterialTheme.typography.bodyLarge)
                }
                else -> {
                    state.progress?.let { BackgroundProgress(it) }
                    Note(R.string.nonphoto_note)
                    if (state.incomplete) Note(R.string.nonphoto_incomplete)
                    Filters(state, viewModel::setFilter)
                    TextButton(onClick = viewModel::toggleAll, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(stringResource(if (state.allSelected) R.string.similar_clear_all else R.string.nonphoto_select_all))
                    }
                    Grid(state, viewModel, onOpen, Modifier.weight(1f))
                    if (state.selected.isNotEmpty()) {
                        val count = state.selected.size
                        ActionSlotBar(
                            listOf(
                                ActionSlot(
                                    Icons.Default.Close,
                                    pluralStringResource(R.plurals.nonphoto_exclude, count, Fmt.number(count)),
                                    viewModel::excludeSelected,
                                    color = TrashRed,
                                ),
                            ),
                        )
                    }
                }
            }
        }
        SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp))
    }
}

/** Before there is anything to list: the first pictures are analysed. The screen stays on, since a locked phone would pause it. */
@Composable
private fun FirstAnalysis(phase: NonPhotoPhase.Analyzing) {
    KeepScreenOn()
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.nonphoto_preparing, Fmt.number(phase.done), Fmt.number(phase.target)),
            style = MaterialTheme.typography.titleMedium,
        )
        LinearProgressIndicator(
            progress = { phase.done.toFloat() / phase.target.coerceAtLeast(1) },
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

/** The rest of the pictures are still being analysed behind the list: a thin bar and how far it has got. */
@Composable
private fun BackgroundProgress(progress: AnalysisProgress) {
    KeepScreenOn()
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        LinearProgressIndicator(
            progress = { progress.done.toFloat() / progress.total.coerceAtLeast(1) },
            modifier = Modifier.fillMaxWidth().height(4.dp),
        )
        Text(
            text = stringResource(R.string.nonphoto_progress, Fmt.number(progress.done), Fmt.number(progress.total)),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
private fun Note(resource: Int) {
    Text(
        text = stringResource(resource),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
private fun Filters(state: NonPhotoUiState, onFilter: (NonPhotoKind?) -> Unit) {
    val counts = state.counts
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                selected = state.filter == null,
                onClick = { onFilter(null) },
                label = { Text(stringResource(R.string.nonphoto_filter_all, Fmt.number(state.entries.size))) },
            )
        }
        for (kind in NonPhotoKind.entries) {
            val count = counts[kind] ?: continue
            item(key = kind.name) {
                FilterChip(
                    selected = state.filter == kind,
                    onClick = { onFilter(kind) },
                    label = { Text(stringResource(kindLabel(kind), Fmt.number(count))) },
                )
            }
        }
    }
}

private fun kindLabel(kind: NonPhotoKind): Int = when (kind) {
    NonPhotoKind.SCREENSHOT -> R.string.nonphoto_kind_screenshot
    NonPhotoKind.TEXT -> R.string.nonphoto_kind_text
    NonPhotoKind.GRAPHIC -> R.string.nonphoto_kind_graphic
}

@Composable
private fun Grid(state: NonPhotoUiState, viewModel: NonPhotoViewModel, onOpen: (List<Long>, Long) -> Unit, modifier: Modifier) {
    val visible = state.visible
    val ids = remember(visible) { visible.map { it.item.id } }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(visible, key = { _, entry -> entry.item.id }) { index, entry ->
            SelectableThumbnail(
                type = entry.item.type,
                id = entry.item.id,
                description = stringResource(R.string.nonphoto_image_description, index + 1),
                decision = state.decisions[entry.item.id],
                action = ThumbnailAction.OpenOrTick(
                    selected = entry.item.id in state.selected,
                    onOpen = { onOpen(ids, entry.item.id) },
                    onToggle = { viewModel.toggle(entry.item.id) },
                ),
            )
        }
    }
}
