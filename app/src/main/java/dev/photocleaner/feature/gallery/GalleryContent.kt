// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.gallery

import androidx.compose.foundation.layout.Arrangement
import dev.photocleaner.ui.common.ThumbnailAction
import dev.photocleaner.feature.permission.MediaAccess
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.runtime.getValue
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
import dev.photocleaner.feature.albums.AlbumsViewModel
import dev.photocleaner.feature.vault.VaultMoveViewModel
import dev.photocleaner.feature.vault.vaultSlot
import dev.photocleaner.feature.albums.rememberAddToAlbum
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.rememberCoroutineScope
import dev.photocleaner.domain.model.MAX_SHARE_ITEMS
import dev.photocleaner.ui.common.rememberShareSlot
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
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
import androidx.compose.ui.text.style.TextAlign
import dev.photocleaner.R
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.MonthSection
import dev.photocleaner.ui.common.ActionSlot
import dev.photocleaner.ui.common.ActionSlotBar
import dev.photocleaner.ui.common.ErrorState
import dev.photocleaner.ui.common.LoadingState
import dev.photocleaner.ui.common.Fmt
import dev.photocleaner.ui.common.SelectableThumbnail
import dev.photocleaner.ui.theme.KeepGreen
import dev.photocleaner.ui.theme.TrashRed

/**
 * The grid mode of a review: every item of the choice, grouped by month. A tap opens the viewer; a long
 * press starts a selection, and then a tap ticks. The title bar above (with the selection count) belongs
 * to the screen that hosts this. It loads itself when it enters the screen.
 */
@Composable
internal fun GalleryContent(
    viewModel: GalleryViewModel,
    albumsViewModel: AlbumsViewModel,
    vaultMoveViewModel: VaultMoveViewModel,
    access: MediaAccess,
    onOpen: (MediaItem) -> Unit,
) {
    // Composed only while the grid is shown, so entering the mode (or a change of access) refreshes it.
    LaunchedEffect(viewModel, access) { viewModel.load() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val shareLimit = stringResource(R.string.share_limit, Fmt.number(MAX_SHARE_ITEMS))
    val shareSlot = rememberShareSlot(items = viewModel::selectedItems) { complete ->
        if (!complete) scope.launch { snackbar.showSnackbar(shareLimit) }
        viewModel.clearSelection()
    }
    val openAlbumSheet = rememberAddToAlbum(albumsViewModel, items = viewModel::selectedItems, onAdded = viewModel::clearSelection)

    val message = state.message
    val text = message?.let { messageText(it) }
    val undoLabel = stringResource(R.string.action_undo)
    LaunchedEffect(message) {
        if (message == null || text == null) return@LaunchedEffect
        val canUndo = message is GalleryMessage.Trashed || message is GalleryMessage.Kept
        val result = snackbar.showSnackbar(text, actionLabel = if (canUndo) undoLabel else null, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) viewModel.undoLast() else viewModel.messageShown()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.loading -> LoadingState()
                    state.error -> ErrorState(stringResource(R.string.gallery_error), onRetry = viewModel::load)
                    state.items.isEmpty() -> Text(
                        text = stringResource(R.string.gallery_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.align(Alignment.Center),
                    )
                    else -> GalleryGrid(state, favorites, onOpen, viewModel::toggle, viewModel::selectAll, viewModel::setColumns)
                }
            }
            if (state.selecting) {
                val selectedBytes = remember(state.items, state.selected) { state.items.sumOf { if (it.id in state.selected) it.sizeBytes else 0L } }
                Text(
                    text = pluralStringResource(R.plurals.gallery_selection_summary, state.selected.size, Fmt.number(state.selected.size), Fmt.size(selectedBytes)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                // Three main actions with their names, as wide as the thumb needs; the rest sits in the "more" menu, named.
                val favoriteSlot = if (state.selected.all { it in favorites }) {
                    // They all are favourites: the heart takes them out; otherwise it adds them.
                    ActionSlot(Icons.Default.Favorite, stringResource(R.string.gallery_action_unfavorite), viewModel::favoriteSelected)
                } else {
                    ActionSlot(Icons.Default.FavoriteBorder, stringResource(R.string.gallery_action_favorite), viewModel::favoriteSelected)
                }
                ActionSlotBar(
                    showLabels = true,
                    slots = listOf(
                        ActionSlot(Icons.Default.Close, stringResource(R.string.gallery_action_trash), viewModel::trashSelected, color = TrashRed),
                        ActionSlot(Icons.Default.Check, stringResource(R.string.gallery_action_keep), viewModel::keepSelected, color = KeepGreen),
                        ActionSlot(Icons.Default.Add, stringResource(R.string.album_action_add), openAlbumSheet),
                    ),
                    // Inside an album there are two more: take the selection out, or make the one selected item the cover.
                    more = listOf(
                        favoriteSlot,
                        shareSlot,
                        vaultSlot(vaultMoveViewModel, items = viewModel::selectedItems, onRequested = viewModel::clearSelection),
                    ) + if (viewModel.albumName != null) {
                        listOf(
                            ActionSlot(Icons.Default.Clear, stringResource(R.string.album_action_remove), viewModel::removeSelectedFromAlbum),
                            ActionSlot(Icons.Default.Star, stringResource(R.string.album_action_cover), viewModel::setCoverOfSelected, enabled = state.selected.size == 1),
                        )
                    } else {
                        emptyList()
                    },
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
    favorites: Set<Long>,
    onOpen: (MediaItem) -> Unit,
    onToggle: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onColumns: (Int) -> Unit,
) {
    val gridState = rememberLazyGridState()
    // Bigger cells need a bigger picture, smaller ones do not need to decode more than they show.
    val thumbnailPx = (LocalWindowInfo.current.containerSize.width / state.columns).coerceIn(200, 600)
    val total = state.items.size
    // Where each month starts in the whole list, so every cell can say "Item N of M" without searching.
    val offsets = remember(state.sections) { startOffsets(state.sections) }

    LazyVerticalGrid(
        columns = GridCells.Fixed(state.columns),
        state = gridState,
        modifier = Modifier.fillMaxSize().pinchToZoom(state.columns, onColumns),
        contentPadding = PaddingValues(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item(key = "count", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = pluralStringResource(R.plurals.gallery_count, total, Fmt.number(total)),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(R.string.gallery_hint_select),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onSelectAll) { Text(stringResource(R.string.gallery_select_all)) }
            }
        }
        state.sections.forEachIndexed { sectionIndex, section ->
            item(key = "m-${section.month}", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = Fmt.monthYear(section.month),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp),
                )
            }
            itemsIndexed(section.items, key = { _, item -> item.id }) { index, item ->
                val position = Fmt.number(offsets[sectionIndex] + index + 1)
                val description = if (item.isVideo) {
                    stringResource(R.string.gallery_video_description, position, Fmt.number(total), Fmt.duration(item.durationMillis))
                } else {
                    stringResource(R.string.gallery_item_description, position, Fmt.number(total))
                }
                SelectableThumbnail(
                    type = item.type,
                    id = item.id,
                    description = description,
                    // While selecting a tap ticks; otherwise it opens the viewer and a long press starts a selection.
                    action = if (state.selecting) {
                        ThumbnailAction.Tick(selected = item.id in state.selected) { onToggle(item.id) }
                    } else {
                        ThumbnailAction.Open(onOpen = { onOpen(item) }, onLongPress = { onToggle(item.id) })
                    },
                    decision = state.decisions[item.id],
                    durationMillis = item.durationMillis,
                    sizePx = thumbnailPx,
                    favorite = item.id in favorites,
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
    is GalleryMessage.Trashed -> pluralStringResource(R.plurals.gallery_msg_trashed, message.count, Fmt.number(message.count))
    is GalleryMessage.Kept -> pluralStringResource(R.plurals.gallery_msg_kept, message.count, Fmt.number(message.count))
    GalleryMessage.Error -> stringResource(R.string.gallery_msg_error)
}
