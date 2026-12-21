// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.gallery

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import dev.photocleaner.ui.common.rememberShareSlot
import dev.photocleaner.feature.albums.AlbumsViewModel
import dev.photocleaner.feature.vault.VaultMoveViewModel
import dev.photocleaner.feature.vault.vaultSlot
import dev.photocleaner.feature.albums.rememberAddToAlbum
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.photocleaner.R
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.feature.review.VideoCardContent
import dev.photocleaner.feature.review.VideoPlayback
import dev.photocleaner.feature.review.rememberVideoPlayback
import dev.photocleaner.platform.uri
import dev.photocleaner.ui.common.ActionSlot
import dev.photocleaner.ui.common.ActionSlotBar
import dev.photocleaner.ui.common.BackTitleRow
import dev.photocleaner.ui.common.ErrorState
import dev.photocleaner.ui.common.LoadingState
import dev.photocleaner.ui.common.Fmt
import dev.photocleaner.ui.theme.KeepGreen
import dev.photocleaner.ui.theme.TrashRed

/**
 * Full-screen viewer behind the grid. It opens at the tapped item, swipes through the items of the same
 * choice (videos play as in the review), and has ✕ and ✓ for the item on screen.
 */
@Composable
fun ViewerScreen(
    onBack: () -> Unit,
    viewModel: ViewerViewModel,
    albumsViewModel: AlbumsViewModel,
    vaultMoveViewModel: VaultMoveViewModel,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
    ) {
        when {
            state.loading -> {
                BackTitleRow(title = "", onBack = onBack)
                LoadingState()
            }
            state.error -> {
                BackTitleRow(title = "", onBack = onBack)
                ErrorState(stringResource(R.string.gallery_error), onRetry = viewModel::load)
            }
            state.items.isEmpty() -> {
                BackTitleRow(title = "", onBack = onBack)
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.gallery_empty), style = MaterialTheme.typography.bodyLarge)
                }
            }
            else -> ViewerPager(state, favorites, albumsViewModel, vaultMoveViewModel, onBack, viewModel::trash, viewModel::keep, viewModel::toggleFavorite)
        }
    }
}

@Composable
private fun ColumnScope.ViewerPager(
    state: ViewerUiState,
    favorites: Set<Long>,
    albumsViewModel: AlbumsViewModel,
    vaultMoveViewModel: VaultMoveViewModel,
    onBack: () -> Unit,
    onTrash: (MediaItem) -> Unit,
    onKeep: (MediaItem) -> Unit,
    onFavorite: (MediaItem) -> Unit,
) {
    val items = state.items
    val pager = rememberPagerState(initialPage = state.startIndex.coerceIn(0, items.lastIndex)) { items.size }
    val current = items[pager.currentPage.coerceIn(0, items.lastIndex)]
    val playback = rememberVideoPlayback(current)
    val decision = state.decisions[current.id]
    val shareSlot = rememberShareSlot(items = { listOf(current) })
    val openAlbumSheet = rememberAddToAlbum(albumsViewModel, items = { listOf(current) })

    BackTitleRow(
        title = stringResource(R.string.viewer_title, Fmt.number(pager.currentPage + 1), Fmt.number(items.size)),
        onBack = onBack,
    ) {
        if (decision == Decision.KEEP) {
            Icon(
                Icons.Default.Check,
                contentDescription = stringResource(R.string.gallery_reviewed),
                tint = KeepGreen,
                modifier = Modifier.padding(end = 16.dp).size(22.dp),
            )
        }
    }
    if (state.saveFailed) {
        Text(
            text = stringResource(R.string.gallery_msg_error),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }

    HorizontalPager(
        state = pager,
        modifier = Modifier.weight(1f),
        key = { items[it].id },
        beyondViewportPageCount = 1,
    ) { page ->
        ViewerPage(
            item = items[page],
            position = page + 1,
            total = items.size,
            isCurrent = page == pager.currentPage,
            playback = playback,
        )
    }

    // Icons only: three labelled buttons do not fit under a picture and their words were cut off.
    ActionSlotBar(
        showLabels = false,
        slots = listOf(
            ActionSlot(Icons.Default.Close, stringResource(R.string.gallery_action_trash), { onTrash(current) }, color = TrashRed),
            // Filled when the page is in Favoritas, an outline when it is not; a tap switches it.
            if (current.id in favorites) {
                ActionSlot(Icons.Default.Favorite, stringResource(R.string.gallery_action_unfavorite), { onFavorite(current) })
            } else {
                ActionSlot(Icons.Default.FavoriteBorder, stringResource(R.string.gallery_action_favorite), { onFavorite(current) })
            },
            ActionSlot(Icons.Default.Add, stringResource(R.string.album_action_add), openAlbumSheet),
            ActionSlot(Icons.Default.Check, stringResource(R.string.gallery_action_keep), { onKeep(current) }, color = KeepGreen),
        ),
        more = listOf(shareSlot, vaultSlot(vaultMoveViewModel, items = { listOf(current) })),
    )
}

@Composable
private fun ViewerPage(
    item: MediaItem,
    position: Int,
    total: Int,
    isCurrent: Boolean,
    playback: VideoPlayback,
) {
    val context = LocalContext.current
    val screen = LocalWindowInfo.current.containerSize
    val request = remember(item.id, screen) {
        ImageRequest.Builder(context).data(item.uri).size(screen.width, screen.height).build()
    }
    val description = if (item.isVideo) {
        stringResource(R.string.gallery_video_description, Fmt.number(position), Fmt.number(total), Fmt.duration(item.durationMillis))
    } else {
        stringResource(R.string.gallery_item_description, Fmt.number(position), Fmt.number(total))
    }
    Box(Modifier.fillMaxSize()) {
        if (item.isVideo) {
            VideoCardContent(
                item = item,
                poster = request,
                description = if (isCurrent) description else null,
                isTop = isCurrent,
                playback = playback,
            )
        } else {
            ZoomableImage(model = request, contentDescription = description)
        }
    }
}
