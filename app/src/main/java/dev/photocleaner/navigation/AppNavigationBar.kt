// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import dev.photocleaner.R
import dev.photocleaner.ui.common.GalleryIcon
import dev.photocleaner.ui.common.trashBadgeText

/** The four places of the app that are always one tap away; the review and the lists inside them have no bar. */
internal enum class TopLevel(val route: String, val label: Int, val icon: ImageVector) {
    Home("home", R.string.nav_home, Icons.Default.Home),
    Gallery("gallery", R.string.nav_gallery, GalleryIcon),
    Trash("trash", R.string.nav_trash, Icons.Default.Delete),
    Settings("settings", R.string.nav_settings, Icons.Default.Settings),
}

internal val topLevelRoutes: Set<String> = TopLevel.entries.map { it.route }.toSet()

/** The bar at the bottom, where the thumb is; the trash carries how many items are in it. */
@Composable
internal fun AppNavigationBar(currentRoute: String?, trashCount: Int, onSelect: (TopLevel) -> Unit) {
    NavigationBar {
        for (place in TopLevel.entries) {
            NavigationBarItem(
                selected = currentRoute == place.route,
                onClick = { onSelect(place) },
                label = { Text(stringResource(place.label)) },
                icon = {
                    if (place == TopLevel.Trash && trashCount > 0) {
                        BadgedBox(badge = { Badge { Text(trashBadgeText(trashCount)) } }) { Icon(place.icon, contentDescription = null) }
                    } else {
                        Icon(place.icon, contentDescription = null)
                    }
                },
            )
        }
    }
}
