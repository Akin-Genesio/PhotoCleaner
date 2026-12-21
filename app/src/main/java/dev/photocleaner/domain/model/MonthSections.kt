// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import java.time.YearMonth
import java.time.ZoneId

/** The items of one month, in the order they were given. */
data class MonthSection(val month: YearMonth, val items: List<MediaItem>)

/**
 * Groups [items] under the month they belong to in [zone] (the phone's own, in the app), months in the order the
 * items give: a newest-first list gives the newest month first, an oldest-first list the oldest. Items keep their given order inside a month, so a newest-first list stays newest-first.
 */
fun sectionsByMonth(items: List<MediaItem>, zone: ZoneId): List<MonthSection> =
    // groupBy keeps the order in which each month first appears, so the sections follow the order of the items.
    items.groupBy { it.yearMonth(zone) }.map { (month, inMonth) -> MonthSection(month, inMonth) }
