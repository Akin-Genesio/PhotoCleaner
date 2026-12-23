// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import dev.photocleaner.domain.model.Category
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.categoriesOf
import dev.photocleaner.domain.model.yearMonth
import java.time.YearMonth
import java.time.ZoneId
import java.util.EnumMap

/** @property pending photos without a decision yet. */
data class Stat(val total: Int, val pending: Int)

/** How much of something is reviewed, 0 to 1; full once nothing is left, and 0 for an empty list. */
fun reviewedFraction(total: Int, pending: Int): Float = if (total == 0) 0f else (total - pending).coerceAtLeast(0).toFloat() / total

data class MonthStat(val month: YearMonth, val total: Int, val pending: Int)

/**
 * What the home screen and the month list show.
 *
 * @property categories only categories that have photos, in the order of [Category].
 * @property months newest first; months without photos are absent.
 */
data class GalleryStats(
    val all: Stat,
    val categories: Map<Category, Stat>,
    val months: List<MonthStat>,
    /** Bursts of the camera's photos, for the "similar photos, camera" button. */
    val similarCamera: SimilarStat = SimilarStat(0, 0),
    /** The other photos, grouped by how they look, for the "similar photos, general" button. */
    val similarGeneral: GeneralSimilarStat = GeneralSimilarStat(0, 0, SimilarStat(0, 0)),
    /** Items the user marked as kept and that are still in the gallery, for the "reviewed items" button. */
    val kept: Int = 0,
    /** The favourites still in the gallery, for the "Favoritas" button. */
    val favorites: Stat = Stat(0, 0),
    /** The albums, by name, for the "Álbuns" buttons. */
    val albums: List<AlbumSummary> = emptyList(),
    /** One picture for each month, the newest item of it, for the months list. */
    val monthCovers: Map<YearMonth, MediaItem> = emptyMap(),
    /** Every decision recorded (kept, trashed or deleted for good): how many items the user has reviewed in all. */
    val reviewed: Int = 0,
)

/**
 * What the "general" similar photos need before they can be listed. Looks can only be compared once every
 * candidate has been analysed, so [groups] is empty until [analyzed] reaches [candidates].
 */
data class GeneralSimilarStat(val candidates: Int, val analyzed: Int, val groups: SimilarStat) {
    val complete: Boolean get() = candidates > 0 && analyzed >= candidates
}

fun computeGalleryStats(items: List<MediaItem>, decidedIds: Set<Long>, zone: ZoneId, favorites: Set<Long> = emptySet()): GalleryStats {
    var total = 0
    var pending = 0
    var favoriteTotal = 0
    var favoritePending = 0
    val byCategory = EnumMap<Category, IntArray>(Category::class.java)
    val byMonth = HashMap<YearMonth, IntArray>()
    val covers = HashMap<YearMonth, MediaItem>()

    for (item in items) {
        val isPending = item.id !in decidedIds
        total++
        if (isPending) pending++
        if (item.id in favorites) {
            favoriteTotal++
            if (isPending) favoritePending++
        }
        for (category in categoriesOf(item)) byCategory.getOrPut(category) { IntArray(2) }.count(isPending)
        val month = item.yearMonth(zone)
        byMonth.getOrPut(month) { IntArray(2) }.count(isPending)
        covers.putIfAbsent(month, item)
    }

    return GalleryStats(
        all = Stat(total, pending),
        favorites = Stat(favoriteTotal, favoritePending),
        categories = byCategory.entries.associate { (category, counts) -> category to Stat(counts[0], counts[1]) },
        months = byMonth.map { (month, counts) -> MonthStat(month, counts[0], counts[1]) }
            .sortedByDescending { it.month },
        monthCovers = covers,
    )
}

/** Groups months (already newest first) under their year, keeping that order. */
fun List<MonthStat>.groupedByYear(): List<Pair<Int, List<MonthStat>>> =
    groupBy { it.month.year }.toList()

// counts[0] = total, counts[1] = pending
private fun IntArray.count(isPending: Boolean) {
    this[0]++
    if (isPending) this[1]++
}
