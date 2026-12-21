// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Share
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.photocleaner.R
import dev.photocleaner.ui.theme.KeepGreen
import dev.photocleaner.ui.theme.TrashRed
import dev.photocleaner.ui.theme.UndoBlue

/** The three buttons under the card: trash, undo, keep. [busy] while the card is flying out. */
@Composable
internal fun ReviewActions(
    canUndo: Boolean,
    busy: Boolean,
    favorite: Boolean,
    onFavorite: () -> Unit,
    onAlbum: () -> Unit,
    onShare: () -> Unit,
    onTrash: () -> Unit,
    onUndo: () -> Unit,
    onKeep: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // The small buttons above the three decisions: favourite, and add to an album.
        Row {
            FavoriteButton(favorite = favorite, enabled = !busy, onClick = onFavorite)
            IconButton(onClick = onShare, enabled = !busy) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = stringResource(R.string.share_action),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onAlbum, enabled = !busy) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.album_review_add),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        DecisionRow(canUndo, busy, onTrash, onUndo, onKeep)
    }
}

/** The heart: filled when the item is in Favoritas, an outline when it is not. A tap switches it. */
@Composable
private fun FavoriteButton(favorite: Boolean, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            imageVector = if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = stringResource(if (favorite) R.string.favorite_remove else R.string.favorite_add),
            tint = if (favorite) TrashRed else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DecisionRow(
    canUndo: Boolean,
    busy: Boolean,
    onTrash: () -> Unit,
    onUndo: () -> Unit,
    onKeep: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DecisionButton(
            onClick = onTrash,
            enabled = !busy,
            color = TrashRed,
            icon = Icons.Default.Close,
            description = stringResource(R.string.action_trash),
        )
        UndoButton(onClick = onUndo, canUndo = canUndo, busy = busy)
        DecisionButton(
            onClick = onKeep,
            enabled = !busy,
            color = KeepGreen,
            icon = Icons.Default.Check,
            description = stringResource(R.string.action_keep),
        )
    }
}

@Composable
private fun DecisionButton(
    onClick: () -> Unit,
    enabled: Boolean,
    color: Color,
    icon: ImageVector,
    description: String,
) {
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(76.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = color,
            contentColor = Color.White,
            // Stay colored while the card flies out; a grey flash between photos looks like a glitch.
            disabledContainerColor = color,
            disabledContentColor = Color.White,
        ),
    ) {
        Icon(icon, contentDescription = description, modifier = Modifier.size(36.dp))
    }
}

/**
 * Smaller than the decision buttons: it is a correction, not the main action.
 *
 * Only [canUndo] changes how it looks (dimmed when there is nothing to undo). While [busy], the card
 * is flying out and a tap must be ignored, but the button keeps its normal look: dimming it for those
 * ~240 ms made it flash on every keep/trash, as if it had been pressed.
 */
@Composable
private fun UndoButton(
    onClick: () -> Unit,
    canUndo: Boolean,
    busy: Boolean,
) {
    FilledIconButton(
        onClick = onClick,
        enabled = canUndo && !busy,
        modifier = Modifier.size(56.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = UndoBlue,
            contentColor = Color.White,
            disabledContainerColor = if (canUndo) UndoBlue else UndoBlue.copy(alpha = 0.38f),
            disabledContentColor = if (canUndo) Color.White else Color.White.copy(alpha = 0.6f),
        ),
    ) {
        Icon(
            imageVector = UndoIcon,
            contentDescription = stringResource(R.string.action_undo),
            modifier = Modifier.size(28.dp),
        )
    }
}
