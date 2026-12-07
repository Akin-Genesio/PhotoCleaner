package dev.photocleaner.ui.trash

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
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.photocleaner.PhotoCleanerApp
import dev.photocleaner.R
import dev.photocleaner.data.TrashItem
import dev.photocleaner.model.MediaType
import dev.photocleaner.model.mediaUri
import dev.photocleaner.ui.BackTitleRow
import dev.photocleaner.ui.LoadingState
import dev.photocleaner.ui.PtBr
import dev.photocleaner.ui.permission.MediaAccess
import dev.photocleaner.ui.theme.TrashRed

private fun trashViewModelFactory(canPrune: Boolean) = viewModelFactory {
    initializer {
        val app = this[APPLICATION_KEY] as PhotoCleanerApp
        TrashViewModel(app.container.trashRepository, canPrune)
    }
}

/**
 * Photos marked with ✕. From here they can be restored to the review, or deleted for good after the
 * system confirms it.
 *
 * @param access with partial access the app cannot tell "deleted elsewhere" from "not shared with me",
 *   so it must not clean up the trash on its own.
 */
@Composable
fun TrashScreen(
    access: MediaAccess,
    onBack: () -> Unit,
    viewModel: TrashViewModel = viewModel(
        factory = remember(access) { trashViewModelFactory(canPrune = access == MediaAccess.FULL) },
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        viewModel.onDeleteResult(result.resultCode == Activity.RESULT_OK)
    }

    // Hand each batch to the system. Keyed on the batch, so the next batch opens the next dialog; if the
    // screen is recreated while a dialog is open, requestInFlight (kept in the ViewModel) stops a second one.
    val pending = state.pendingDelete
    LaunchedEffect(pending) {
        if (pending != null && !viewModel.state.value.requestInFlight) {
            try {
                val uris = pending.map { mediaUri(it.type, it.mediaId) }
                val sender = MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender
                viewModel.onRequestLaunched()
                launcher.launch(IntentSenderRequest.Builder(sender).build())
            } catch (e: Exception) {
                viewModel.onDeleteRequestFailed()
            }
        }
    }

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

            if (hasItems || state.freedBytes > 0) TrashSummary(state)

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.loading -> LoadingState()
                    !hasItems -> EmptyTrash()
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
                    onDelete = viewModel::delete,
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

@Composable
private fun TrashSummary(state: TrashUiState) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        if (state.items.isNotEmpty()) {
            val count = state.items.size
            Text(
                text = pluralStringResource(R.plurals.trash_summary, count, PtBr.number(count), PtBr.size(state.totalBytes)),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        if (state.freedBytes > 0) {
            Text(
                text = stringResource(R.string.trash_freed, PtBr.size(state.freedBytes)),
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
    }
}

@Composable
private fun TrashGrid(
    items: List<TrashItem>,
    selected: Set<Long>,
    enabled: Boolean,
    onToggle: (Long) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(items, key = { _, item -> item.mediaId }) { index, item ->
            TrashThumb(
                item = item,
                position = index + 1,
                total = items.size,
                selected = item.mediaId in selected,
                enabled = enabled,
                onToggle = { onToggle(item.mediaId) },
            )
        }
    }
}

@Composable
private fun TrashThumb(
    item: TrashItem,
    position: Int,
    total: Int,
    selected: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val context = LocalContext.current
    val request = remember(item.mediaId) {
        ImageRequest.Builder(context)
            .data(mediaUri(item.type, item.mediaId))
            .size(300)
            .crossfade(false)
            .build()
    }
    val description = stringResource(
        if (item.type == MediaType.VIDEO) R.string.trash_video_description else R.string.trash_photo_description,
        PtBr.number(position),
        PtBr.number(total),
    )

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            // toggleable merges its children's semantics into one node, so the label lives on the image:
            // a screen reader then says "Foto 3 de 59 na lixeira, checkbox, not checked" as a single item.
            .toggleable(value = selected, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() }),
    ) {
        AsyncImage(
            model = request,
            contentDescription = description,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (item.type == MediaType.VIDEO) {
            // A still frame looks like a photo, so videos carry a play mark.
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
            )
        }
        if (selected) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            )
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(24.dp),
            )
        }
    }
}

@Composable
private fun ActionBar(
    selectedCount: Int,
    enabled: Boolean,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val count = PtBr.number(selectedCount)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedButton(onClick = onRestore, enabled = enabled, modifier = Modifier.weight(1f)) {
            Text(
                if (selectedCount == 0) {
                    stringResource(R.string.trash_restore_all)
                } else {
                    stringResource(R.string.trash_restore_selected, count)
                },
            )
        }
        Button(
            onClick = onDelete,
            enabled = enabled,
            colors = ButtonDefaults.buttonColors(containerColor = TrashRed, contentColor = Color.White),
            modifier = Modifier.weight(1f),
        ) {
            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text(
                if (selectedCount == 0) {
                    stringResource(R.string.trash_delete_all)
                } else {
                    stringResource(R.string.trash_delete_selected, count)
                },
            )
        }
    }
}

@Composable
private fun EmptyTrash() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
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
        )
    }
}

@Composable
private fun messageText(message: TrashMessage): String = when (message) {
    is TrashMessage.Deleted -> pluralStringResource(
        R.plurals.trash_msg_deleted,
        message.count,
        PtBr.number(message.count),
        PtBr.size(message.bytes),
    )
    is TrashMessage.PartlyDeleted -> stringResource(
        R.string.trash_msg_partly,
        PtBr.number(message.deleted),
        PtBr.number(message.remaining),
    )
    is TrashMessage.Restored -> pluralStringResource(
        R.plurals.trash_msg_restored,
        message.count,
        PtBr.number(message.count),
    )
    TrashMessage.NotDeleted -> stringResource(R.string.trash_msg_not_deleted)
    TrashMessage.Error -> stringResource(R.string.trash_msg_error)
}
