// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.photocleaner.R
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.platform.rememberShare

/**
 * The share button of an [ActionSlotBar]: offers what [items] returns when tapped, then tells [onShared] whether all
 * of it was offered (false when the limit left some out).
 */
@Composable
fun rememberShareSlot(items: () -> List<MediaItem>, onShared: (complete: Boolean) -> Unit = {}): ActionSlot {
    val share = rememberShare()
    return ActionSlot(Icons.Default.Share, stringResource(R.string.share_action), { onShared(share(items())) })
}
