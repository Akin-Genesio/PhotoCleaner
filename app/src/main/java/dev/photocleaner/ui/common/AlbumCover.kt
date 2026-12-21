// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.platform.mediaUri

/** A small square picture of [item]: an album's cover, or one choice in the strip that picks it. An empty album has no cover: a blank square. */
@Composable
fun AlbumCover(item: MediaItem?, modifier: Modifier = Modifier, side: Dp = 48.dp, description: String? = null) {
    val context = LocalContext.current
    val request = remember(item?.id, item?.type, side) {
        item?.let { ImageRequest.Builder(context).data(mediaUri(it.type, it.id)).size(256).crossfade(false).build() }
    }
    Box(
        modifier = modifier
            .size(side)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (request != null) {
            AsyncImage(model = request, contentDescription = description, contentScale = ContentScale.Crop, modifier = Modifier.size(side))
        }
    }
}
