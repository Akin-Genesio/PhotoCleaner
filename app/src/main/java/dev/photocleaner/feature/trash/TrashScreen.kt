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
import dev.photocleaner.domain.write.MediaWrite
import dev.photocleaner.feature.permission.MediaAccess
import dev.photocleaner.platform.WriteRequestEffect
import dev.photocleaner.ui.common.BackTitleRow
import dev.photocleaner.ui.common.LoadingState
import dev.photocleaner.ui.common.PtBr
import dev.photocleaner.ui.common.title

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
    val snackbar = remember { SnackbarHostState() }

    WriteRequestEffect(
        write = MediaWrite.Delete,
        pending = state.pendingDelete,
        isInFlight = { viewModel.state.value.requestInFlight },
        onLaunched = viewModel::onRequestLaunched,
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
