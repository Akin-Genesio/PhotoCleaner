// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.reviewed

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.R
import dev.photocleaner.domain.model.MediaType
import dev.photocleaner.ui.common.ActionSlot
import dev.photocleaner.ui.common.ActionSlotBar
import dev.photocleaner.ui.common.BackTitleRow
import dev.photocleaner.ui.common.ErrorState
import dev.photocleaner.ui.common.LoadingState
import dev.photocleaner.ui.common.Fmt
import dev.photocleaner.ui.common.SelectableThumbnail
import dev.photocleaner.ui.common.ThumbnailAction
import dev.photocleaner.ui.theme.TrashRed

/**
 * Everything marked as kept, laid out like the trash: tick items one by one or all at once, then send
 * them back to the review ("Restaurar") or to the trash ("Excluir"). With nothing ticked, the buttons
 * act on every item.
 */
@Composable
fun ReviewedScreen(
    onBack: () -> Unit,
    viewModel: ReviewedViewModel,
) {
    LaunchedEffect(viewModel) { viewModel.load() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    val message = state.message
    val text = when (message) {
        is ReviewedMessage.Restored -> pluralStringResource(R.plurals.reviewed_msg_restored, message.count, Fmt.number(message.count))
        is ReviewedMessage.Trashed -> pluralStringResource(R.plurals.reviewed_msg_trashed, message.count, Fmt.number(message.count))
        ReviewedMessage.Error -> stringResource(R.string.gallery_msg_error)
        null -> null
    }
    val undoLabel = stringResource(R.string.action_undo)
    LaunchedEffect(message) {
        if (message == null || text == null) return@LaunchedEffect
        val canUndo = message !is ReviewedMessage.Error
        val result = snackbar.showSnackbar(text, actionLabel = if (canUndo) undoLabel else null, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) viewModel.undoLast() else viewModel.messageShown()
    }

    // Back first clears the selection, then leaves.
    BackHandler(enabled = state.selected.isNotEmpty()) { viewModel.clearSelection() }

    val selectedCount = state.selected.size
    val hasItems = state.items.isNotEmpty()

    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(Modifier.fillMaxSize()) {
            BackTitleRow(
                title = if (selectedCount > 0) {
                    pluralStringResource(R.plurals.trash_selected, selectedCount, selectedCount)
                } else {
                    stringResource(R.string.reviewed_title)
                },
                onBack = onBack,
            ) {
                if (hasItems) {
                    if (selectedCount > 0) {
                        TextButton(onClick = viewModel::clearSelection) { Text(stringResource(R.string.trash_clear_selection)) }
                    } else {
                        TextButton(onClick = viewModel::selectAll) { Text(stringResource(R.string.trash_select_all)) }
                    }
                }
            }
            if (hasItems) {
                val count = state.items.size
                Text(
                    text = pluralStringResource(R.plurals.reviewed_summary, count, Fmt.number(count), Fmt.size(state.totalBytes)),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.loading -> LoadingState()
                    state.error -> ErrorState(stringResource(R.string.reviewed_error), onRetry = viewModel::load)
                    !hasItems -> EmptyReviewed()
                    else -> ReviewedGrid(state, viewModel::toggle)
                }
            }

            if (hasItems) {
                if (selectedCount == 0) {
                    // Nothing ticked: one calm action. Deleting everything that was kept is not offered at all.
                    FilledTonalButton(
                        onClick = viewModel::restore,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.reviewed_back_to_review))
                    }
                } else {
                    val count = Fmt.number(selectedCount)
                    ActionSlotBar(
                        listOf(
                            ActionSlot(Icons.Default.Refresh, stringResource(R.string.trash_restore_selected, count), viewModel::restore),
                            ActionSlot(Icons.Default.Close, stringResource(R.string.trash_delete_selected, count), viewModel::trash, color = TrashRed),
                        ),
                    )
                }
            }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp),
        )
    }
}

@Composable
private fun ReviewedGrid(state: ReviewedUiState, onToggle: (Long) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(state.items, key = { _, item -> item.id }) { index, item ->
            val description = stringResource(
                if (item.type == MediaType.VIDEO) R.string.reviewed_video_description else R.string.reviewed_item_description,
                Fmt.number(index + 1),
                Fmt.number(state.items.size),
            )
            SelectableThumbnail(
                type = item.type,
                id = item.id,
                description = description,
                action = ThumbnailAction.Tick(selected = item.id in state.selected) { onToggle(item.id) },
                decision = Decision.KEEP,
                durationMillis = item.durationMillis,
            )
        }
    }
}

@Composable
private fun EmptyReviewed() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.reviewed_empty), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.reviewed_empty_hint), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}
