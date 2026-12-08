package dev.photocleaner.feature.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.photocleaner.R
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.MonthSection
import dev.photocleaner.ui.common.ActionSlot
import dev.photocleaner.ui.common.ActionSlotBar
import dev.photocleaner.ui.common.ErrorState
import dev.photocleaner.ui.common.LoadingState
import dev.photocleaner.ui.common.PtBr
import dev.photocleaner.ui.common.SelectableThumbnail
import dev.photocleaner.ui.theme.KeepGreen
import dev.photocleaner.ui.theme.TrashRed

/**
 * The grid mode of a review: every item of the choice, grouped by month. A tap opens the viewer; a long
 * press starts a selection, and then a tap ticks. The title bar above (with the selection count) belongs
 * to the screen that hosts this.
 */
@Composable
internal fun GalleryContent(
    state: GalleryUiState,
    onOpen: (MediaItem) -> Unit,
    onToggle: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onTrashSelected: () -> Unit,
    onKeepSelected: () -> Unit,
    onUndo: () -> Unit,
    onMessageShown: () -> Unit,
    onRetry: () -> Unit,
    onColumns: (Int) -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }

    val message = state.message
    val text = message?.let { messageText(it) }
    val undoLabel = stringResource(R.string.action_undo)
    LaunchedEffect(message) {
        if (message == null || text == null) return@LaunchedEffect
        val canUndo = message is GalleryMessage.Trashed || message is GalleryMessage.Kept
        val result = snackbar.showSnackbar(text, actionLabel = if (canUndo) undoLabel else null, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) onUndo() else onMessageShown()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.loading -> LoadingState()
                    state.error -> ErrorState(stringResource(R.string.gallery_error), onRetry = onRetry)
                    state.items.isEmpty() -> Text(
                        text = stringResource(R.string.gallery_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.align(Alignment.Center),
                    )
                    else -> GalleryGrid(state, onOpen, onToggle, onSelectAll, onColumns)
                }
            }
            if (state.selecting) {
                ActionSlotBar(
                    listOf(
                        ActionSlot(Icons.Default.Close, stringResource(R.string.gallery_action_trash), onTrashSelected, color = TrashRed),
                        ActionSlot(Icons.Default.Check, stringResource(R.string.gallery_action_keep), onKeepSelected, color = KeepGreen),
                    ),
                )
            }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp),
        )
    }
}

@Composable
private fun GalleryGrid(
    state: GalleryUiState,
    onOpen: (MediaItem) -> Unit,
    onToggle: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onColumns: (Int) -> Unit,
) {
    val gridState = rememberLazyGridState()
    // The gesture below lives as long as the grid, so it reads the latest values through these.
    val latestColumns by rememberUpdatedState(state.columns)
    val latestOnColumns by rememberUpdatedState(onColumns)
    // Bigger cells need a bigger picture, smaller ones do not need to decode more than they show.
    val thumbnailPx = (LocalWindowInfo.current.containerSize.width / state.columns).coerceIn(200, 600)
    val total = state.items.size
    // Where each month starts in the whole list, so every cell can say "Item N of M" without searching.
    val offsets = remember(state.sections) { startOffsets(state.sections) }

    LazyVerticalGrid(
        columns = GridCells.Fixed(state.columns),
        state = gridState,
        modifier = Modifier
            .fillMaxSize()
            // Two fingers zoom the grid (opening makes thumbnails bigger); one finger scrolls and taps as usual.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val steps = PinchSteps(latestColumns)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.size >= 2) {
                            val columns = steps.onScale(event.calculateZoom())
                            if (columns != latestColumns) latestOnColumns(columns)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentPadding = PaddingValues(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item(key = "count", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = pluralStringResource(R.plurals.gallery_count, total, PtBr.number(total)),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onSelectAll) { Text(stringResource(R.string.gallery_select_all)) }
            }
        }
        state.sections.forEachIndexed { sectionIndex, section ->
            item(key = "m-${section.month}", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = PtBr.monthYear(section.month),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp),
                )
            }
            itemsIndexed(section.items, key = { _, item -> item.id }) { index, item ->
                val position = PtBr.number(offsets[sectionIndex] + index + 1)
                val description = if (item.isVideo) {
                    stringResource(R.string.gallery_video_description, position, PtBr.number(total), PtBr.duration(item.durationMillis))
                } else {
                    stringResource(R.string.gallery_item_description, position, PtBr.number(total))
                }
                SelectableThumbnail(
                    type = item.type,
                    id = item.id,
                    description = description,
                    selected = item.id in state.selected,
                    enabled = true,
                    // While selecting a tap ticks; otherwise it opens the viewer.
                    onClick = { if (state.selecting) onToggle(item.id) else onOpen(item) },
                    selecting = state.selecting,
                    onLongClick = { onToggle(item.id) },
                    decision = state.decisions[item.id],
                    durationMillis = item.durationMillis,
                    sizePx = thumbnailPx,
                )
            }
        }
    }
}

private fun startOffsets(sections: List<MonthSection>): List<Int> {
    var running = 0
    return sections.map { section -> running.also { running += section.items.size } }
}

@Composable
private fun messageText(message: GalleryMessage): String = when (message) {
    is GalleryMessage.Trashed -> pluralStringResource(R.plurals.gallery_msg_trashed, message.count, PtBr.number(message.count))
    is GalleryMessage.Kept -> pluralStringResource(R.plurals.gallery_msg_kept, message.count, PtBr.number(message.count))
    GalleryMessage.Error -> stringResource(R.string.gallery_msg_error)
}
