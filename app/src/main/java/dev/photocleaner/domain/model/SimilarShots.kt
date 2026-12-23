// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Longest pause between two shots of the same burst. */
const val SIMILAR_GAP_MILLIS = 10_000L

/** A longer series is cut into blocks of this many photos, so a group stays something one can compare. */
const val SIMILAR_MAX_GROUP = 30

/** Which photos a "similar photos" screen looks at: the camera's, matched by capture date, or all others, matched by how they look. */
enum class SimilarKind { Camera, General }

/** A photo from the camera folder with a real capture date: bursts can be told from the date alone. */
fun isCameraShot(item: MediaItem): Boolean =
    item.type == MediaType.IMAGE && item.hasRealDateTaken && Category.Camera in categoriesOf(item)

/**
 * Photos taken one after the other, or that look alike. [items] are oldest first, at least two.
 *
 * @property key the name of the group: the id of its first photo when it was found. It is carried along when
 *   photos leave the group (to the trash), so the group keeps its name for as long as it exists.
 */
data class SimilarGroup(val items: List<MediaItem>, val key: Long = items.first().id)

data class SimilarStat(val groups: Int, val photos: Int)

/**
 * Finds bursts among the camera's photos ([isCameraShot]): photos taken within [maxGapMillis] of the one
 * before, chained. Only photos with a real capture date count (a date taken from the file's age says nothing
 * about when the shot was made), and
 * what is in the trash is left out. Photos already kept stay, so they can be compared with the rest.
 * Newest group first.
 */
fun findSimilarGroups(
    items: List<MediaItem>,
    decisions: Map<Long, Decision>,
    maxGapMillis: Long = SIMILAR_GAP_MILLIS,
    maxGroupSize: Int = SIMILAR_MAX_GROUP,
): List<SimilarGroup> {
    val candidates = items
        .filter { isCameraShot(it) && decisions[it.id] != Decision.TRASH }
        .sortedWith(compareBy<MediaItem>({ it.dateTakenMillis }, { it.id }))

    val groups = ArrayList<SimilarGroup>()
    var run = ArrayList<MediaItem>()
    fun closeRun() {
        for (block in run.chunked(maxGroupSize)) if (block.size >= 2) groups += SimilarGroup(block)
        run = ArrayList()
    }
    for (item in candidates) {
        if (run.isNotEmpty() && item.dateTakenMillis - run.last().dateTakenMillis > maxGapMillis) closeRun()
        run.add(item)
    }
    closeRun()
    return groups.asReversed()
}

fun List<SimilarGroup>.stat() = SimilarStat(groups = size, photos = sumOf { it.items.size })

data class DayBlock(val date: LocalDate, val groups: List<SimilarGroup>)

data class MonthBlock(val month: YearMonth, val days: List<DayBlock>)

data class YearBlock(val year: Int, val months: List<MonthBlock>)

/** Groups under their day, month and year (the day of a group is its first photo's, in [zone]), keeping the newest-first order. */
fun groupsByDay(groups: List<SimilarGroup>, zone: ZoneId): List<YearBlock> =
    groups.groupBy { it.items.first().dayIn(zone) }
        .map { (date, ofDay) -> DayBlock(date, ofDay) }
        .groupBy { YearMonth.from(it.date) }
        .map { (month, days) -> MonthBlock(month, days) }
        .groupBy { it.month.year }
        .map { (year, months) -> YearBlock(year, months) }

private fun MediaItem.dayIn(zone: ZoneId): LocalDate =
    java.time.Instant.ofEpochMilli(dateTakenMillis).atZone(zone).toLocalDate()

/** For each photo of [items] that was shot with others a few seconds apart, how many others: "has 2 similar". Photos with none are absent. */
fun similarCounts(items: List<MediaItem>): Map<Long, Int> =
    HashMap<Long, Int>().also { counts -> findSimilarGroups(items, emptyMap()).forEach { g -> g.items.forEach { counts[it.id] = g.items.size - 1 } } }
