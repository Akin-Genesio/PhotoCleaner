// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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

/**
 * Everything under the card: the three small named actions, the three decisions (delete, undo, keep), each with its name,
 * and a hint that the card can be swiped. [busy] while the card is flying out.
 */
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
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            SmallAction(
                icon = if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                iconTint = if (favorite) TrashRed else null,
                label = stringResource(if (favorite) R.string.favorite_remove else R.string.favorite_add),
                enabled = !busy,
                onClick = onFavorite,
            )
            SmallAction(icon = Icons.Default.Share, label = stringResource(R.string.share_action), enabled = !busy, onClick = onShare)
            SmallAction(icon = Icons.Default.Add, label = stringResource(R.string.review_action_album), enabled = !busy, onClick = onAlbum)
        }
        DecisionRow(canUndo, busy, onTrash, onUndo, onKeep)
        GestureHint()
    }
}

/** A named secondary action, 48 dp tall to touch. */
@Composable
private fun SmallAction(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit, iconTint: Color? = null) {
    FilledTonalButton(onClick = onClick, enabled = enabled, contentPadding = PaddingValues(horizontal = 12.dp)) {
        Icon(icon, contentDescription = null, tint = iconTint ?: androidx.compose.material3.LocalContentColor.current, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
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
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Named(stringResource(R.string.action_trash)) {
            DecisionButton(
                onClick = onTrash,
                enabled = !busy,
                color = TrashRed,
                icon = Icons.Default.Close,
                description = stringResource(R.string.action_trash),
            )
        }
        Named(stringResource(R.string.action_undo)) { UndoButton(onClick = onUndo, canUndo = canUndo, busy = busy) }
        Named(stringResource(R.string.action_keep)) {
            DecisionButton(
                onClick = onKeep,
                enabled = !busy,
                color = KeepGreen,
                icon = Icons.Default.Check,
                description = stringResource(R.string.action_keep),
            )
        }
    }
}

/** A button with its name under it: color alone never says what a button does. */
@Composable
private fun Named(label: String, button: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        button()
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 4.dp))
    }
}

/** The card can be swiped: "← to delete", "to keep →". */
@Composable
private fun GestureHint() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(R.string.review_hint_trash), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.review_hint_keep), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
 * Smaller than the decision buttons: it is a correction, not the main action. A tonal blue, the same in both themes, and
 * not the brand's solid blue, which is for the main action and for links.
 *
 * Only [canUndo] changes how it looks (dimmed when there is nothing to undo). While [busy], the card is flying out and a
 * tap must be ignored, but the button keeps its normal look: dimming it for those ~240 ms made it flash on every keep/trash.
 */
@Composable
private fun UndoButton(
    onClick: () -> Unit,
    canUndo: Boolean,
    busy: Boolean,
) {
    val container = MaterialTheme.colorScheme.primaryContainer
    val content = MaterialTheme.colorScheme.onPrimaryContainer
    FilledTonalIconButton(
        onClick = onClick,
        enabled = canUndo && !busy,
        modifier = Modifier.size(56.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = if (canUndo) container else container.copy(alpha = 0.38f),
            disabledContentColor = if (canUndo) content else content.copy(alpha = 0.5f),
        ),
    ) {
        Icon(
            imageVector = UndoIcon,
            contentDescription = stringResource(R.string.action_undo),
            modifier = Modifier.size(28.dp),
        )
    }
}
