// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp
import dev.photocleaner.R

/**
 * Opens the trash; the badge shows how many items are in it. The badge hangs out of the icon's top-right corner, so it
 * sits beside the button, not inside it ([IconButton] clips what it holds), and the whole keeps some room at its end:
 * at the screen's edge the badge would be cut off otherwise.
 */
@Composable
fun TrashShortcut(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.padding(end = BADGE_ROOM)) {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = pluralStringResource(R.plurals.trash_button_description, count, count),
            )
        }
        if (count > 0) {
            Badge(modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = 6.dp)) {
                Text(trashBadgeText(count), maxLines = 1, softWrap = false)
            }
        }
    }
}

private val BADGE_ROOM = 8.dp

/** What the badge writes: the count, or "99+" from 100 on, so two big digits never get cut off. */
fun trashBadgeText(count: Int): String = if (count > 99) "99+" else count.toString()
