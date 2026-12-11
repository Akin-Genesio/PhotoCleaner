package dev.photocleaner.domain.model

import java.time.YearMonth
import java.time.ZoneId

/** The items of one month, in the order they were given. */
data class MonthSection(val month: YearMonth, val items: List<MediaItem>)

/**
 * Groups [items] under the month they belong to in [zone] (the phone's own, in the app), newest month
 * first (or oldest first, for [order]). Items keep their given order inside a month, so a newest-first list stays newest-first.
 */
fun sectionsByMonth(items: List<MediaItem>, zone: ZoneId, order: SortOrder = SortOrder.NewestFirst): List<MonthSection> =
    items.groupBy { it.yearMonth(zone) }
        .map { (month, inMonth) -> MonthSection(month, inMonth) }
        .sortedBy { it.month }
        .inOrder(order.other) // sorted oldest first above, then turned to the wanted order
