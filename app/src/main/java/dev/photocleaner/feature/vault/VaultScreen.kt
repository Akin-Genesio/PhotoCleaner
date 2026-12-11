package dev.photocleaner.feature.vault

import android.net.Uri
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import coil3.compose.AsyncImage
import dev.photocleaner.R
import dev.photocleaner.domain.model.MediaType
import dev.photocleaner.domain.model.VaultItem
import dev.photocleaner.feature.review.rememberReviewPlayer
import dev.photocleaner.platform.VaultAuth
import dev.photocleaner.ui.common.ActionSlot
import dev.photocleaner.ui.common.ActionSlotBar
import dev.photocleaner.ui.common.BackTitleRow
import dev.photocleaner.ui.common.PtBr
import dev.photocleaner.ui.theme.TrashRed
import java.io.File

/**
 * The vault. Closed, it only offers to open with the phone's lock; open, it shows the grid, a viewer, and what can be
 * done with the items. While it is on screen the system is told to keep it out of screenshots and the recent apps.
 */
@Composable
fun VaultScreen(onBack: () -> Unit, viewModel: VaultViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Nothing of the vault in screenshots, screen recordings or the recent-apps thumbnail.
    DisposableEffect(context) {
        val window = context.fragmentActivity()?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    val authTitle = stringResource(R.string.vault_auth_title)
    val authSubtitle = stringResource(R.string.vault_auth_subtitle)
    var asking by remember { mutableStateOf(false) }
    val unlock = {
        val activity = context.fragmentActivity()
        if (activity != null && !asking) {
            asking = true
            VaultAuth.authenticate(
                activity, authTitle, authSubtitle,
                onSuccess = {
                    asking = false
                    viewModel.unlockedByUser()
                },
                onFailure = { asking = false },
            )
        }
    }
    LaunchedEffect(state.unlocked) { if (!state.unlocked) unlock() }

    val message = state.message
    val text = when (message) {
        is VaultMessage.Restored -> stringResource(R.string.vault_restored, message.count, message.asked)
        VaultMessage.Error -> stringResource(R.string.vault_error)
        null -> null
    }
    LaunchedEffect(message) {
        if (text != null) {
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
            viewModel.messageShown()
        }
    }

    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.vault_delete_title)) },
            text = { Text(stringResource(R.string.vault_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.deleteForever()
                }) { Text(stringResource(R.string.vault_delete_confirm), color = TrashRed) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.vault_cancel)) } },
        )
    }

    BackHandler(enabled = state.viewing != null || state.selecting) {
        if (state.viewing != null) viewModel.closeViewer() else viewModel.clearSelection()
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        BackTitleRow(
            title = if (state.selecting) pluralStringResource(R.plurals.gallery_selected, state.selected.size, state.selected.size) else stringResource(R.string.vault_title),
            onBack = onBack,
            trailing = {
                if (state.unlocked && state.items.isNotEmpty()) {
                    TextButton(onClick = { if (state.selecting) viewModel.clearSelection() else viewModel.selectAll() }) {
                        Text(stringResource(if (state.selecting) R.string.trash_clear_selection else R.string.gallery_select_all))
                    }
                }
            },
        )
        when {
            !state.unlocked -> Locked(onUnlock = unlock)
            state.items.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.vault_empty), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(24.dp))
            }
            state.viewing != null -> VaultViewer(state, viewModel, Modifier.weight(1f))
            else -> VaultGrid(state, viewModel, Modifier.weight(1f))
        }
        if (state.unlocked && (state.selecting || state.viewing != null)) {
            ActionSlotBar(
                showLabels = false,
                slots = listOf(
                    ActionSlot(Icons.Default.Delete, stringResource(R.string.vault_action_delete), { confirmDelete = true }, color = TrashRed),
                    ActionSlot(Icons.Default.Refresh, stringResource(R.string.vault_action_restore), viewModel::restore),
                ),
            )
        }
    }
}

@Composable
private fun Locked(onUnlock: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.vault_locked), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
        Button(onClick = onUnlock, modifier = Modifier.padding(top = 16.dp)) { Text(stringResource(R.string.vault_unlock)) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultGrid(state: VaultUiState, viewModel: VaultViewModel, modifier: Modifier) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(state.items, key = { it.uuid }) { item ->
            val picked = item.uuid in state.selected
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .combinedClickable(
                        role = Role.Button,
                        onClick = { if (state.selecting) viewModel.toggle(item.uuid) else viewModel.open(item.uuid) },
                        onLongClick = { viewModel.toggle(item.uuid) },
                    ),
            ) {
                AsyncImage(
                    model = File(viewModel.pathOf(item)),
                    contentDescription = stringResource(if (item.type == MediaType.VIDEO) R.string.vault_item_video else R.string.vault_item_photo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (item.type == MediaType.VIDEO) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.align(Alignment.Center).size(36.dp).clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.45f)),
                    )
                }
                if (picked) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp).size(24.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VaultViewer(state: VaultUiState, viewModel: VaultViewModel, modifier: Modifier) {
    val items = state.items
    val start = items.indexOfFirst { it.uuid == state.viewing }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start) { items.size }
    val player = rememberReviewPlayer()
    val current = items[pager.currentPage.coerceIn(0, items.lastIndex)]
    LaunchedEffect(current.uuid) {
        player.bind(if (current.type == MediaType.VIDEO) Uri.fromFile(File(viewModel.pathOf(current))) else null, playing = true, muted = false)
    }
    HorizontalPager(state = pager, modifier = modifier.fillMaxSize(), key = { items[it].uuid }) { page ->
        val item = items[page]
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            AsyncImage(
                model = File(viewModel.pathOf(item)),
                contentDescription = stringResource(R.string.vault_item_photo),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            if (item.uuid == current.uuid && item.type == MediaType.VIDEO) {
                player.player?.let { exo ->
                    ContentFrame(player = exo, modifier = Modifier.fillMaxSize(), surfaceType = SURFACE_TYPE_TEXTURE_VIEW, contentScale = ContentScale.Fit, shutter = {})
                }
            }
        }
    }
}
