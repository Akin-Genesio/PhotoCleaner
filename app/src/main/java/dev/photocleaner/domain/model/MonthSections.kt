package dev.photocleaner.domain.model

import java.time.YearMonth
import java.time.ZoneId

/** The items of one month, in the order they were given. */
data class MonthSection(val month: YearMonth, val items: List<MediaItem>)

/**
 * Groups [items] under the month they belong to in [zone] (the phone's own, in the app), newest month
 * first. Items keep their given order inside a month, so a newest-first list stays newest-first.
 */
fun sectionsByMonth(items: List<MediaItem>, zone: ZoneId): List<MonthSection> =
    items.groupBy { it.yearMonth(zone) }
        .map { (month, inMonth) -> MonthSection(month, inMonth) }
        .sortedByDescending { it.month }
