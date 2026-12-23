// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.photocleaner.R
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.feature.permission.MediaAccess
import dev.photocleaner.feature.review.GalleryChip
import dev.photocleaner.feature.review.GalleryChips
import dev.photocleaner.feature.review.ReviewChrome
import dev.photocleaner.feature.review.ReviewMode
import dev.photocleaner.feature.review.ReviewScreen
import dev.photocleaner.feature.vault.VaultMoveViewModel

/**
 * The Gallery place of the bottom bar: the grid of everything, narrowed by the chips. Which chip is on, and the view models of
 * each choice, are kept here, so the navigation host only has to put the tab on its route.
 */
@Composable
internal fun GalleryTab(
    access: MediaAccess,
    vaultMove: VaultMoveViewModel,
    trashCount: Int,
    onOpenViewer: (MediaFilter, MediaItem) -> Unit,
    onOpenTrash: () -> Unit,
) {
    var chip by rememberSaveable { mutableStateOf(GalleryChip.All) }
    val filter = chip.filter
    val key = filter.toRouteArg()
    ReviewScreen(
        access = access,
        filter = filter,
        chrome = ReviewChrome(
            title = stringResource(R.string.nav_gallery),
            onBack = null,
            initialMode = ReviewMode.Gallery,
            chips = { GalleryChips(selected = chip, onSelect = { chip = it }) },
        ),
        viewModel = viewModel(key = "review-$key", factory = remember(filter) { reviewViewModelFactory(filter) }),
        galleryViewModel = viewModel(key = "gallery-$key", factory = remember(filter) { galleryViewModelFactory(filter) }),
        albumsViewModel = viewModel(factory = albumsViewModelFactory),
        vaultMoveViewModel = vaultMove,
        onOpenViewer = { item -> onOpenViewer(filter, item) },
        trashCount = trashCount,
        onOpenTrash = onOpenTrash,
    )
}
