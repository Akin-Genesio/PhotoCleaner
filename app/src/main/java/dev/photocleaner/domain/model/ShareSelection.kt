// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

/** The most items one share offers; the app that receives them applies its own, usually lower, limits. */
const val MAX_SHARE_ITEMS = 100

/** The type that fits all of [items]: photos only, videos only, or `*` / `*` when they are mixed. */
fun shareMimeType(items: List<MediaItem>): String = when {
    items.all { it.type == MediaType.IMAGE } -> "image/*"
    items.all { it.type == MediaType.VIDEO } -> "video/*"
    else -> "*/*"
}

/** What is shared out of [items]: the first [MAX_SHARE_ITEMS]. */
fun shareable(items: List<MediaItem>): List<MediaItem> = items.take(MAX_SHARE_ITEMS)
