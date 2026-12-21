// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.navigation

import dev.photocleaner.domain.model.Category
import dev.photocleaner.domain.model.MediaFilter
import java.time.YearMonth

/**
 * Text that travels in the navigation route: `all`, `cat-whatsapp` or `month-2024-03`. Kept here,
 * not in the domain, because how a filter is written into a route is the navigation's business.
 */
internal fun MediaFilter.toRouteArg(): String = when (this) {
    MediaFilter.All -> "all"
    is MediaFilter.InCategory -> "cat-${category.name.lowercase()}"
    is MediaFilter.Month -> "month-$month"
    MediaFilter.Favorites -> "favorites"
    is MediaFilter.InAlbum -> "album-${hex(name)}"
}

/** Anything unrecognised falls back to [MediaFilter.All] instead of crashing on a stale or hand-typed route. */
internal fun mediaFilterFromRoute(arg: String?): MediaFilter = when {
    arg == null -> MediaFilter.All
    arg == "favorites" -> MediaFilter.Favorites
    arg.startsWith("album-") -> unhex(arg.removePrefix("album-"))?.let(MediaFilter::InAlbum) ?: MediaFilter.All
    arg.startsWith("cat-") -> Category.entries
        .firstOrNull { it.name.lowercase() == arg.removePrefix("cat-") }
        ?.let(MediaFilter::InCategory) ?: MediaFilter.All
    arg.startsWith("month-") -> runCatching { YearMonth.parse(arg.removePrefix("month-")) }
        .getOrNull()?.let(MediaFilter::Month) ?: MediaFilter.All
    else -> MediaFilter.All
}

// An album's name can hold spaces, accents and symbols, which a route would mangle; its bytes in hex are safe everywhere.
private fun hex(text: String): String = text.toByteArray(Charsets.UTF_8).joinToString("") { "%02x".format(it) }

private fun unhex(text: String): String? {
    if (text.isEmpty() || text.length % 2 != 0) return null
    return try {
        String(ByteArray(text.length / 2) { text.substring(it * 2, it * 2 + 2).toInt(16).toByte() }, Charsets.UTF_8)
    } catch (e: NumberFormatException) {
        null
    }
}
