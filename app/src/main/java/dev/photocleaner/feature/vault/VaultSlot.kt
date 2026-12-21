// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.vault

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.photocleaner.R
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.ui.common.ActionSlot

/** The "move to the vault" button of an action bar: asks the move for what [items] returns when tapped. */
@Composable
fun vaultSlot(viewModel: VaultMoveViewModel, items: () -> List<MediaItem>, onRequested: () -> Unit = {}): ActionSlot =
    ActionSlot(Icons.Default.Lock, stringResource(R.string.vault_action_move), {
        viewModel.request(items())
        onRequested()
    })
