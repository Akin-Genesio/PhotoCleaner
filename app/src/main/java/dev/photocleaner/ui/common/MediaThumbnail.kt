// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.ui.common

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.photocleaner.R
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaType
import dev.photocleaner.platform.mediaUri
import dev.photocleaner.ui.theme.KeepGreen
import dev.photocleaner.ui.theme.TrashRed

/** What touching a thumbnail does. Each case carries only what it uses. */
sealed interface ThumbnailAction {
    /** The cell is a tick box, announced as a checkbox: a tap ticks or unticks it. */
    data class Tick(val selected: Boolean, val onToggle: () -> Unit) : ThumbnailAction

    /** A tap opens the item; a long press starts a selection. */
    data class Open(val onOpen: () -> Unit, val onLongPress: () -> Unit) : ThumbnailAction

    /** A tap on the picture opens it; the box in its corner, a target of its own, ticks it. */
    data class OpenOrTick(val selected: Boolean, val onOpen: () -> Unit, val onToggle: () -> Unit) : ThumbnailAction
}

/**
 * A square thumbnail shared by every grid (trash, gallery, albums). Videos carry a play mark and,
 * when [durationMillis] is known, their length. [description] is the screen-reader label of the cell,
 * and [action] says what touching it does.
 *
 * @param sizePx the side to decode the picture at; grids with bigger cells ask for more.
 * @param decision what the user already decided about the item; kept items carry a green ✓ so they read as reviewed.
 * @param favorite whether the item is in Favoritas; it carries a small red heart.
 * @param onFavorite when set, the heart is shown on every item (an outline when it is not a favourite) and a tap on it
 *   switches the favourite, for screens where the cells are not just looked at.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SelectableThumbnail(
    type: MediaType,
    id: Long,
    description: String,
    action: ThumbnailAction,
    enabled: Boolean = true,
    decision: Decision? = null,
    durationMillis: Long = 0,
    sizePx: Int = 300,
    favorite: Boolean = false,
    onFavorite: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val request = remember(type, id, sizePx) {
        ImageRequest.Builder(context)
            .data(mediaUri(type, id))
            .size(sizePx)
            .crossfade(false)
            .build()
    }
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(
                when (action) {
                    // toggleable merges its children's semantics into one node, so the label lives on the image:
                    // a screen reader then says "Foto 3 de 59 na lixeira, checkbox, not checked" as a single item.
                    is ThumbnailAction.Tick ->
                        Modifier.toggleable(value = action.selected, enabled = enabled, role = Role.Checkbox, onValueChange = { action.onToggle() })
                    is ThumbnailAction.Open ->
                        Modifier.combinedClickable(enabled = enabled, role = Role.Button, onClick = action.onOpen, onLongClick = action.onLongPress)
                    is ThumbnailAction.OpenOrTick ->
                        Modifier.clickable(enabled = enabled, role = Role.Button, onClick = action.onOpen)
                },
            ),
    ) {
        AsyncImage(
            model = request,
            contentDescription = description,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (type == MediaType.VIDEO) {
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
        if (decision == Decision.KEEP) {
            // Already reviewed and kept: a green check, so the user knows it needs no more attention.
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(KeepGreen)
                    .padding(2.dp),
            )
        }
        if (type == MediaType.VIDEO && durationMillis > 0) {
            Text(
                text = Fmt.duration(durationMillis),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
        if (favorite || onFavorite != null) {
            // Above the length of a video, which sits in the same corner.
            val lift = if (type == MediaType.VIDEO && durationMillis > 0) 26.dp else 0.dp
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = lift)
                    .size(if (onFavorite != null) 44.dp else 30.dp)
                    .then(if (onFavorite != null) Modifier.clickable(role = Role.Button, onClick = onFavorite) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = stringResource(if (favorite) R.string.favorite_remove else R.string.favorite_add),
                    tint = if (favorite) TrashRed else Color.White,
                    modifier = Modifier
                        .size(20.dp)
                        .shadow(2.dp, CircleShape, clip = false),
                )
            }
        }
        if (action is ThumbnailAction.OpenOrTick) {
            if (action.selected) {
                // A frame instead of a tint, so the picture can still be judged for sharpness.
                Box(Modifier.fillMaxSize().border(3.dp, TrashRed, RoundedCornerShape(8.dp)))
            }
            val tickLabel = stringResource(R.string.similar_tick)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(48.dp)
                    .toggleable(value = action.selected, enabled = enabled, role = Role.Checkbox, onValueChange = { action.onToggle() })
                    .semantics { contentDescription = tickLabel },
                contentAlignment = Alignment.Center,
            ) {
                if (action.selected) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = TrashRed, modifier = Modifier.size(28.dp).background(Color.White, CircleShape))
                } else {
                    Box(Modifier.size(26.dp).background(Color.Black.copy(alpha = 0.25f), CircleShape).border(2.dp, Color.White, CircleShape))
                }
            }
        }
        if (action is ThumbnailAction.Tick && action.selected) {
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
