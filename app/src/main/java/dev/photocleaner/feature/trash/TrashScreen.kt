// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.trash

import android.app.Activity
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Surface
import dev.photocleaner.R
import dev.photocleaner.feature.permission.MediaAccess
import dev.photocleaner.platform.WriteRequestEffect
import dev.photocleaner.ui.common.BackTitleRow
import dev.photocleaner.ui.common.LoadingState
import dev.photocleaner.ui.common.Fmt
import dev.photocleaner.ui.common.title

/**
 * Photos marked with ✕. From here they can be restored to the review, or deleted for good after the
 * system confirms it.
 *
 * @param needsDeleteConfirmation whether the app must ask before deleting, because the system will not (it does
 *   not when the app has the media-management access).
 * @param access with partial access the app cannot tell "deleted elsewhere" from "not shared with me",
 *   so it must not clean up the trash on its own.
 */
@Composable
fun TrashScreen(
    access: MediaAccess,
    needsDeleteConfirmation: () -> Boolean,
    onBack: () -> Unit,
    viewModel: TrashViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    WriteRequestEffect(
        coordinator = viewModel.writeCoordinator,
        onFailed = viewModel::onDeleteRequestFailed,
        onResult = viewModel::onDeleteResult,
    )

    val messageText = state.message?.let { messageText(it) }
    LaunchedEffect(state.message) {
        if (messageText != null) {
            snackbar.showSnackbar(messageText)
            viewModel.messageShown()
        }
    }

    // Back first clears the selection, then leaves.
    BackHandler(enabled = state.selected.isNotEmpty()) { viewModel.clearSelection() }

    val selectedCount = state.selected.size
    val hasItems = state.items.isNotEmpty()
    var confirmingDelete by remember { mutableStateOf(false) }
    if (confirmingDelete) {
        val count = if (selectedCount > 0) selectedCount else state.items.size
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.delete_forever_title)) },
            text = { Text(pluralStringResource(R.plurals.delete_forever_body, count, Fmt.number(count))) },
            confirmButton = {
                TextButton(onClick = {
                    confirmingDelete = false
                    viewModel.delete()
                }) { Text(stringResource(R.string.delete_forever_confirm)) }
            },
            dismissButton = { TextButton(onClick = { confirmingDelete = false }) { Text(stringResource(R.string.delete_forever_cancel)) } },
        )
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
        ) {
            BackTitleRow(
                title = if (selectedCount > 0) {
                    pluralStringResource(R.plurals.trash_selected, selectedCount, selectedCount)
                } else {
                    stringResource(R.string.trash_title)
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

            if (hasItems) TrashSummary(state)

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.loading -> LoadingState()
                    !hasItems -> EmptyTrash(freedBytes = state.freedBytes, onBackToReview = onBack)
                    else -> TrashGrid(
                        items = state.items,
                        selected = state.selected,
                        enabled = !state.deleting,
                        onToggle = viewModel::toggle,
                    )
                }
            }

            if (hasItems) {
                ActionBar(
                    selectedCount = selectedCount,
                    enabled = !state.deleting,
                    onRestore = viewModel::restore,
                    onDelete = { if (needsDeleteConfirmation()) confirmingDelete = true else viewModel.delete() },
                )
            }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
                .padding(bottom = 88.dp),
        )
    }
}

/** What is in the trash and what has been freed so far, in a card; and that nothing leaves the phone before the user confirms. */
@Composable
private fun TrashSummary(state: TrashUiState) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (state.items.isNotEmpty()) {
                val count = state.items.size
                Text(
                    text = pluralStringResource(R.plurals.trash_summary, count, Fmt.number(count), Fmt.size(state.totalBytes)),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (state.freedBytes > 0) {
                Text(
                    text = stringResource(R.string.trash_freed, Fmt.size(state.freedBytes)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (state.batchCount > 1) {
                Text(
                    text = stringResource(R.string.trash_batch, state.batch, state.batchCount),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (state.items.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.trash_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

/** An empty trash that invites: an icon, what the trash is for, a way back to the review and the reward so far. */
@Composable
private fun EmptyTrash(freedBytes: Long, onBackToReview: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape, modifier = Modifier.size(96.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(48.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.trash_empty),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.trash_empty_hint),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onBackToReview, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.trash_back_to_review)) }
        if (freedBytes > 0) {
            Text(
                text = stringResource(R.string.trash_freed, Fmt.size(freedBytes)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Composable
private fun messageText(message: TrashMessage): String = when (message) {
    is TrashMessage.Deleted -> pluralStringResource(
        R.plurals.trash_msg_deleted,
        message.count,
        Fmt.number(message.count),
        Fmt.size(message.bytes),
    )
    is TrashMessage.PartlyDeleted -> stringResource(
        R.string.trash_msg_partly,
        Fmt.number(message.deleted),
        Fmt.number(message.remaining),
    )
    is TrashMessage.Restored -> pluralStringResource(
        R.plurals.trash_msg_restored,
        message.count,
        Fmt.number(message.count),
    )
    TrashMessage.NotDeleted -> stringResource(R.string.trash_msg_not_deleted)
    TrashMessage.Error -> stringResource(R.string.trash_msg_error)
}
