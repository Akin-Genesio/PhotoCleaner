// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import java.time.LocalDate
import kotlin.random.Random

/**
 * Where the photo of the day may come from. [all] takes every photo of the phone and ignores the rest; otherwise a
 * photo qualifies when it is in any chosen category or album, or is a favourite when [favorites] is on. [onlyKept]
 * narrows either to the photos the user marked as kept.
 */
data class WidgetSource(
    val all: Boolean = false,
    val categories: Set<Category> = setOf(Category.Camera, Category.Instagram),
    val albums: Set<String> = emptySet(),
    val favorites: Boolean = false,
    val onlyKept: Boolean = false,
)

/** The categories a user can pick for the widget: Screenshots only come in through "all", and videos never do. */
val WIDGET_CATEGORIES: List<Category> = listOf(Category.Camera, Category.WhatsApp, Category.Instagram, Category.Downloads)

/** The photo on show and the day it was drawn for. */
data class PhotoOfTheDay(val id: Long, val day: LocalDate)

/**
 * The photos the widget may draw from: photos only (never videos), never what is in the trash, and as [source] says.
 * Albums are matched by name, ignoring case.
 */
fun widgetPool(
    items: List<MediaItem>,
    decisions: Map<Long, Decision>,
    source: WidgetSource,
    favorites: Set<Long>,
    albums: List<AlbumRecord>,
): List<MediaItem> {
    val albumIds = albums
        .filter { record -> source.albums.any { it.equals(record.name, ignoreCase = true) } }
        .flatMapTo(HashSet()) { it.members }
    return items.filter { item ->
        item.type == MediaType.IMAGE &&
            decisions[item.id] != Decision.TRASH &&
            (!source.onlyKept || decisions[item.id] == Decision.KEEP) &&
            (
                source.all ||
                    categoriesOf(item).any { it in source.categories } ||
                    item.id in albumIds ||
                    (source.favorites && item.id in favorites)
                )
    }
}

/** A random photo of [pool], never [excludeId] while there is another to show; null for an empty pool. */
fun pickPhoto(pool: List<MediaItem>, excludeId: Long?, random: Random): MediaItem? {
    val others = pool.filter { it.id != excludeId }
    return (others.ifEmpty { pool }).randomOrNull(random)
}
