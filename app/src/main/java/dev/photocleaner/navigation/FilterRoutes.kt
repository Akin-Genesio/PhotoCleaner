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
}

/** Anything unrecognised falls back to [MediaFilter.All] instead of crashing on a stale or hand-typed route. */
internal fun mediaFilterFromRoute(arg: String?): MediaFilter = when {
    arg == null -> MediaFilter.All
    arg == "favorites" -> MediaFilter.Favorites
    arg.startsWith("cat-") -> Category.entries
        .firstOrNull { it.name.lowercase() == arg.removePrefix("cat-") }
        ?.let(MediaFilter::InCategory) ?: MediaFilter.All
    arg.startsWith("month-") -> runCatching { YearMonth.parse(arg.removePrefix("month-")) }
        .getOrNull()?.let(MediaFilter::Month) ?: MediaFilter.All
    else -> MediaFilter.All
}
