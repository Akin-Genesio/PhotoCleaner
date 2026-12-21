// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.albums

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.photocleaner.R
import dev.photocleaner.domain.model.AlbumNameProblem
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.ui.common.AlbumCover
import dev.photocleaner.ui.common.Fmt

/** The words for a name the rules turn down. */
@Composable
internal fun AlbumNameProblem.text(): String = stringResource(
    when (this) {
        AlbumNameProblem.Empty -> R.string.album_problem_empty
        AlbumNameProblem.TooLong -> R.string.album_problem_too_long
        AlbumNameProblem.Taken -> R.string.album_problem_taken
    },
)

/**
 * Where [items] go: an album that exists, or a new one with a name and a cover picked from [items]. Adding is started
 * here and moves nothing; the caller only learns, through [onAdded], that it was started (the review also keeps and
 * advances then).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToAlbumSheet(
    items: List<MediaItem>,
    viewModel: AlbumsViewModel,
    onDismiss: () -> Unit,
    onAdded: () -> Unit,
) {
    LaunchedEffect(viewModel) { viewModel.load() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun add(album: String, cover: Long?) {
        viewModel.add(items, album, cover)
        onAdded()
        onDismiss()
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.album_sheet_title), style = MaterialTheme.typography.titleLarge)
            NewAlbum(items, viewModel, ::add)
            if (state.albums.isNotEmpty()) {
                Text(stringResource(R.string.album_existing), style = MaterialTheme.typography.titleSmall)
                for (album in state.albums) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { add(album.name, null) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AlbumCover(album.cover, description = stringResource(R.string.album_cover_description, album.name))
                        Column(Modifier.weight(1f)) {
                            Text(album.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                            Text(
                                pluralStringResource(R.plurals.gallery_count, album.total, Fmt.number(album.total)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The name field, the strip that picks the cover from the photos being added, and the button that creates the album. */
@Composable
private fun NewAlbum(items: List<MediaItem>, viewModel: AlbumsViewModel, onChoose: (String, Long?) -> Unit) {
    var name by remember { mutableStateOf("") }
    var cover by remember { mutableStateOf(items.firstOrNull()?.id) }
    val problem = viewModel.nameProblem(name)
    // An empty field is not an error to show yet, only a reason to wait.
    val shownProblem = problem.takeIf { name.isNotEmpty() }

    Text(stringResource(R.string.album_new), style = MaterialTheme.typography.titleSmall)
    OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text(stringResource(R.string.album_name_hint)) },
        singleLine = true,
        isError = shownProblem != null,
        supportingText = shownProblem?.let { { Text(it.text()) } },
        modifier = Modifier.fillMaxWidth(),
    )
    Text(stringResource(R.string.album_cover_pick), style = MaterialTheme.typography.labelMedium)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items.take(30), key = { it.id }) { item ->
            AlbumCover(
                item = item,
                side = 64.dp,
                modifier = Modifier
                    .clickable { cover = item.id }
                    .then(
                        if (item.id == cover) {
                            Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                        } else {
                            Modifier
                        },
                    ),
            )
        }
    }
    Button(onClick = { onChoose(name.trim(), cover) }, enabled = problem == null, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.album_create))
    }
    Spacer(Modifier.height(4.dp))
}

/**
 * The state and the sheet of "add to album" for a screen: shows [AddToAlbumSheet] for what [items] returns when the
 * returned function is called. [onAdded] runs once the user has chosen an album.
 */
@Composable
fun rememberAddToAlbum(viewModel: AlbumsViewModel, items: () -> List<MediaItem>, onAdded: () -> Unit = {}): () -> Unit {
    var open by remember { mutableStateOf(false) }
    if (open) AddToAlbumSheet(items = items(), viewModel = viewModel, onDismiss = { open = false }, onAdded = onAdded)
    return { open = true }
}
