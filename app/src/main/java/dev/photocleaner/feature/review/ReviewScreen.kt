// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import androidx.compose.foundation.layout.Arrangement
import dev.photocleaner.feature.gallery.GalleryViewModel
import dev.photocleaner.feature.gallery.GalleryContent
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.TextButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import dev.photocleaner.domain.model.SortOrder
import androidx.compose.material3.Text
import dev.photocleaner.feature.albums.text
import dev.photocleaner.feature.albums.AlbumsViewModel
import dev.photocleaner.feature.vault.VaultMoveViewModel
import dev.photocleaner.feature.albums.rememberAddToAlbum
import dev.photocleaner.platform.rememberShare
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.photocleaner.R
import dev.photocleaner.feature.albums.CoverSheet
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.feature.permission.MediaAccess
import dev.photocleaner.platform.uri
import dev.photocleaner.ui.common.BackTitleRow
import dev.photocleaner.ui.common.LoadingState
import dev.photocleaner.ui.common.Fmt
import dev.photocleaner.ui.common.TrashShortcut
import dev.photocleaner.ui.common.title
import kotlinx.coroutines.launch

/**
 * What was chosen on the home screen (all, a category, a month), in one of two modes picked under the
 * title: [ReviewMode.Selection], the swipe review (the default), or [ReviewMode.Gallery], a grid of
 * the same choice.
 *
 * @param filter sets the title, the queue and "X of Y reviewed".
 * @param access reloads the gallery when it changes, e.g. the user upgrades from partial to full access.
 * @param onOpenViewer a grid cell was tapped.
 * @param trashCount items in the trash, shown on the shortcut that opens it (hidden while grid items are ticked).
 */
@Composable
fun ReviewScreen(
    access: MediaAccess,
    filter: MediaFilter,
    onBack: (() -> Unit)?,
    viewModel: ReviewViewModel,
    galleryViewModel: GalleryViewModel,
    albumsViewModel: AlbumsViewModel,
    vaultMoveViewModel: VaultMoveViewModel,
    onOpenViewer: (MediaItem) -> Unit,
    trashCount: Int,
    onOpenTrash: () -> Unit,
    /** The Gallery tab of the bottom bar: no back arrow, opens in the grid, and shows [chips] to narrow it. */
    topLevel: Boolean = false,
    chips: (@Composable () -> Unit)? = null,
) {
    val back: () -> Unit = onBack ?: {}
    // Every opening starts in the choice's default mode; the mode is only remembered through rotation.
    var mode by rememberSaveable { mutableStateOf(if (topLevel) ReviewMode.Gallery else defaultReviewMode(filter)) }
    // Back in Selection, reload the queue so it reflects what was decided in the grid (which loads itself).
    val sort by viewModel.sortOrder.collectAsStateWithLifecycle()
    LaunchedEffect(access, mode) { if (mode == ReviewMode.Selection) viewModel.load() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val saveFailed by viewModel.saveFailed.collectAsStateWithLifecycle()
    val celebrations by viewModel.celebrations.collectAsStateWithLifecycle()
    celebrations.firstOrNull()?.let { CelebrationDialog(it, onDismiss = viewModel::celebrationShown) }
    val gallery by galleryViewModel.state.collectAsStateWithLifecycle()
    val selecting = mode == ReviewMode.Gallery && gallery.selecting
    var renaming by remember { mutableStateOf(false) }
    var disbanding by remember { mutableStateOf(false) }
    var changingCover by remember { mutableStateOf(false) }
    val albumName = galleryViewModel.albumName
    if (albumName != null && changingCover) {
        CoverSheet(
            items = gallery.items,
            onSave = {
                galleryViewModel.setCover(it)
                changingCover = false
            },
            onDismiss = { changingCover = false },
        )
    }
    if (albumName != null && renaming) {
        RenameAlbumDialog(
            album = albumName,
            viewModel = albumsViewModel,
            onRename = { newName ->
                galleryViewModel.renameAlbum(newName)
                back() // this screen is about the old name, which is gone
            },
            onDismiss = { renaming = false },
        )
    }
    if (albumName != null && disbanding) {
        DeleteAlbumDialog(
            onConfirm = {
                galleryViewModel.deleteAlbum()
                back()
            },
            onDismiss = { disbanding = false },
        )
    }

    // Back first clears the grid selection, then leaves.
    BackHandler(enabled = selecting) { galleryViewModel.clearSelection() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
    ) {
        BackTitleRow(
            title = if (selecting) {
                pluralStringResource(R.plurals.gallery_selected, gallery.selected.size, Fmt.number(gallery.selected.size))
            } else if (topLevel) {
                stringResource(R.string.nav_gallery)
            } else {
                filter.title()
            },
            onBack = onBack,
        ) {
            when {
                selecting -> TextButton(onClick = galleryViewModel::clearSelection) {
                    Text(stringResource(R.string.trash_clear_selection))
                }
                mode == ReviewMode.Gallery -> if (!gallery.loading && !gallery.error) CounterPair(gallery.kept, gallery.trashed)
                else -> when (val s = state) {
                    is ReviewUiState.Reviewing -> CounterPair(s.kept, s.trashed)
                    is ReviewUiState.Done -> CounterPair(s.kept, s.trashed)
                    else -> Unit
                }
            }
            if (!selecting && albumName != null) {
                AlbumMenu(onCover = { changingCover = true }, onRename = { renaming = true }, onDelete = { disbanding = true })
            }
        }
        Box(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            if (!selecting) SortToggle(sort, viewModel::toggleSort, Modifier.align(Alignment.CenterStart))
            ModeToggle(mode = mode, onChange = { mode = it }, modifier = Modifier.align(Alignment.Center))
            if (!selecting) TrashShortcut(trashCount, onOpenTrash, Modifier.align(Alignment.CenterEnd))
        }
        if (chips != null && mode == ReviewMode.Gallery && !selecting) chips()
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (mode) {
                ReviewMode.Selection -> SwipeReview(state, saveFailed, viewModel, albumsViewModel, back)
                ReviewMode.Gallery -> GalleryContent(galleryViewModel, albumsViewModel, vaultMoveViewModel, access, onOpenViewer)
            }
        }
    }
}

/** Switches between newest first and oldest first; the arrow shows which one is on. */
@Composable
private fun SortToggle(order: SortOrder, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val newest = order == SortOrder.NewestFirst
    IconButton(onClick = onToggle, modifier = modifier) {
        Icon(
            imageVector = if (newest) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
            contentDescription = stringResource(if (newest) R.string.sort_newest_first else R.string.sort_oldest_first),
        )
    }
}

/** The two modes as a two-button switch; the current one is marked. */
@Composable
private fun ModeToggle(mode: ReviewMode, onChange: (ReviewMode) -> Unit, modifier: Modifier = Modifier) {
    val modes = ReviewMode.entries
    SingleChoiceSegmentedButtonRow(modifier) {
        modes.forEachIndexed { index, option ->
            SegmentedButton(
                selected = mode == option,
                onClick = { onChange(option) },
                shape = SegmentedButtonDefaults.itemShape(index, modes.size),
            ) {
                Text(
                    stringResource(
                        when (option) {
                            ReviewMode.Selection -> R.string.mode_selection
                            ReviewMode.Gallery -> R.string.mode_gallery
                        },
                    ),
                )
            }
        }
    }
}

/** The swipe review: loading, empty, error, done and the card stack. */
@Composable
private fun SwipeReview(
    state: ReviewUiState,
    saveFailed: Boolean,
    viewModel: ReviewViewModel,
    albumsViewModel: AlbumsViewModel,
    onBack: () -> Unit,
) {
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val freedBytes by viewModel.freedBytes.collectAsStateWithLifecycle()
    when (val s = state) {
        ReviewUiState.Loading -> LoadingState()
        ReviewUiState.Empty -> Message(
            title = stringResource(R.string.review_empty),
            actionLabel = stringResource(R.string.action_back),
            onAction = onBack,
        )
        ReviewUiState.Error -> Message(
            title = stringResource(R.string.review_error),
            actionLabel = stringResource(R.string.action_back),
            onAction = onBack,
        )
        is ReviewUiState.Done -> Message(
            title = stringResource(R.string.review_done_title),
            body = stringResource(
                R.string.review_done_summary,
                Fmt.number(s.kept),
                Fmt.number(s.trashed),
            ),
            actionLabel = if (s.canUndo) stringResource(R.string.review_undo_last) else null,
            onAction = viewModel::undo,
            secondaryLabel = stringResource(R.string.action_back),
            onSecondary = onBack,
        )
        is ReviewUiState.Reviewing -> ReviewContent(
            state = s,
            saveFailed = saveFailed,
            freedBytes = freedBytes,
            favorite = s.current.id in favorites,
            onToggleFavorite = viewModel::toggleFavorite,
            albumsViewModel = albumsViewModel,
            onKeep = viewModel::keep,
            onTrash = viewModel::trash,
            onUndo = viewModel::undo,
        )
    }
}

@Composable
private fun ReviewContent(
    state: ReviewUiState.Reviewing,
    saveFailed: Boolean,
    freedBytes: Long,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    albumsViewModel: AlbumsViewModel,
    onKeep: () -> Unit,
    onTrash: () -> Unit,
    onUndo: () -> Unit,
) {
    val context = LocalContext.current
    val screen = LocalWindowInfo.current.containerSize
    val scope = rememberCoroutineScope()

    // One request builder for display and preloading: the size is part of Coil's memory-cache key,
    // so both must use the same size for the preloaded bitmap to be a cache hit.
    fun request(item: MediaItem) = ImageRequest.Builder(context)
        .data(item.uri)
        .size(screen.width, screen.height)
        .build()

    LaunchedEffect(state.upcoming) {
        val loader = SingletonImageLoader.get(context)
        state.upcoming.forEach { loader.enqueue(request(it)) }
    }

    // The state is created here, above the cards and the buttons, because both drive the same animation.
    var stackWidth by remember { mutableFloatStateOf(0f) }
    val swipe = remember(state.current.id) { SwipeCardState(widthPx = { stackWidth }) }

    val playback = rememberVideoPlayback(state.current)

    val onDecided: (SwipeDirection) -> Unit = { direction ->
        when (direction) {
            SwipeDirection.Right -> onKeep()
            SwipeDirection.Left -> onTrash()
        }
    }
    fun commit(direction: SwipeDirection) {
        scope.launch { swipe.swipe(direction)?.let(onDecided) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ReviewProgress(reviewed = state.reviewed, total = state.total, freedBytes = freedBytes, saveFailed = saveFailed)
        Spacer(Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .onSizeChanged { stackWidth = it.width.toFloat() },
        ) {
            // Bottom card first. The stable key keeps the composition of the card that moves up from
            // "next" to "current", so its image is already on screen and nothing flickers.
            for (item in listOfNotNull(state.upcoming.firstOrNull(), state.current)) {
                key(item.id) {
                    val isTop = item.id == state.current.id
                    SwipeCard(swipe = swipe, isTop = isTop, onSwiped = onDecided) {
                        val poster = remember(item.id, screen) { request(item) }
                        val position = Fmt.number(state.position)
                        val total = Fmt.number(state.total)
                        if (item.isVideo) {
                            VideoCardContent(
                                item = item,
                                poster = poster,
                                description = if (isTop) {
                                    stringResource(R.string.video_card_description, position, total, Fmt.duration(item.durationMillis))
                                } else {
                                    null
                                },
                                isTop = isTop,
                                playback = playback,
                            )
                        } else {
                            AsyncImage(
                                model = poster,
                                contentDescription = if (isTop) {
                                    stringResource(R.string.review_photo_description, position, total)
                                } else {
                                    null
                                },
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }

        ReviewMeta(item = state.current, similar = state.similar)

        // Adding to an album also keeps the item and moves on, with the same flight as the keep button.
        val share = rememberShare()
        val openAlbumSheet = rememberAddToAlbum(albumsViewModel, items = { listOf(state.current) }) { commit(SwipeDirection.Right) }
        ReviewActions(
            canUndo = state.canUndo,
            busy = swipe.isBusy,
            favorite = favorite,
            // Adding a favourite also keeps the item and moves on, with the same flight as the keep button.
            onAlbum = openAlbumSheet,
            onShare = { share(listOf(state.current)) },
            onFavorite = {
                onToggleFavorite()
                if (!favorite) commit(SwipeDirection.Right)
            },
            onTrash = { commit(SwipeDirection.Left) },
            onUndo = onUndo,
            onKeep = { commit(SwipeDirection.Right) },
        )
    }
}

/** Totals over every session and filter: kept so far, and sent to the trash. */

/** The album's own actions, at the right edge of the title bar. */
@Composable
private fun AlbumMenu(onCover: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.album_menu_description))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.album_menu_cover)) }, onClick = { open = false; onCover() })
            DropdownMenuItem(text = { Text(stringResource(R.string.album_menu_rename)) }, onClick = { open = false; onRename() })
            DropdownMenuItem(text = { Text(stringResource(R.string.album_menu_delete)) }, onClick = { open = false; onDelete() })
        }
    }
}

@Composable
private fun RenameAlbumDialog(album: String, viewModel: AlbumsViewModel, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    LaunchedEffect(viewModel) { viewModel.load() }
    // The names that exist are read once the dialog is up; until then a name looks fine, and the field re-checks as it loads.
    viewModel.state.collectAsStateWithLifecycle().value
    var name by remember { mutableStateOf(album) }
    val problem = viewModel.nameProblem(name, except = album)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.album_rename_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                isError = problem != null,
                supportingText = problem?.let { { Text(it.text()) } },
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onRename(name.trim()) },
                enabled = problem == null && name.trim() != album,
            ) { Text(stringResource(R.string.album_rename_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.album_cancel)) } },
    )
}

@Composable
private fun DeleteAlbumDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.album_delete_title)) },
        text = { Text(stringResource(R.string.album_delete_body)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.album_delete_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.album_cancel)) } },
    )
}
