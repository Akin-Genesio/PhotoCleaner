// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import dev.photocleaner.R
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * One button of an [ActionSlotBar]. Screens hand the bar a list of these, so a new action (favourite,
 * add to album, share) is one more entry in the list rather than a change to the bar.
 */
data class ActionSlot(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    /** Background of the button; the theme's primary colour when null. */
    val color: Color? = null,
)

/**
 * A row of equally wide action buttons, for what can be done with the current selection or item.
 *
 * @param showLabels false for a bar that is too tight for words (the full-screen viewer): the buttons show only
 *   their icon, and the label stays as the screen reader's description.
 * @param more the less common actions: when there are any, a "more" button at the end opens a menu that lists
 *   them with icon and name, so the bar keeps room for the main buttons.
 */
@Composable
fun ActionSlotBar(slots: List<ActionSlot>, modifier: Modifier = Modifier, showLabels: Boolean = true, more: List<ActionSlot> = emptyList()) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        for (slot in slots) {
            Button(
                onClick = slot.onClick,
                enabled = slot.enabled,
                modifier = Modifier.weight(1f).semantics { contentDescription = slot.label },
                colors = if (slot.color != null) ButtonDefaults.buttonColors(containerColor = slot.color, contentColor = Color.White) else ButtonDefaults.buttonColors(),
                // The default padding would squeeze an icon out of a narrow button.
                contentPadding = if (showLabels) PaddingValues(horizontal = 8.dp) else PaddingValues(horizontal = 4.dp),
            ) {
                Icon(slot.icon, contentDescription = null, modifier = Modifier.size(if (showLabels) 18.dp else 24.dp))
                if (showLabels) {
                    Spacer(Modifier.width(4.dp))
                    Text(slot.label, maxLines = 1, softWrap = false)
                }
            }
        }
        if (more.isNotEmpty()) {
            var open by remember { mutableStateOf(false) }
            // With labels the main buttons need the room: the menu button is only as wide as its icon.
            Box(if (showLabels) Modifier.width(56.dp) else Modifier.weight(1f)) {
                Button(
                    onClick = { open = true },
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.action_more), modifier = Modifier.size(24.dp))
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    for (slot in more) {
                        DropdownMenuItem(
                            text = { Text(slot.label) },
                            leadingIcon = { Icon(slot.icon, contentDescription = null) },
                            enabled = slot.enabled,
                            onClick = {
                                open = false
                                slot.onClick()
                            },
                        )
                    }
                }
            }
        }
    }
}
