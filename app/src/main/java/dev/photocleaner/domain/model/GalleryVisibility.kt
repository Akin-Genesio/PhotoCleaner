package dev.photocleaner.domain.model

/**
 * What the gallery grid and the viewer show of a choice: everything except what is in the trash, so
 * sending an item there makes it leave, and undoing brings it back. Kept items stay (they are marked).
 * One rule for both screens, so they can never disagree about which items exist.
 */
fun List<MediaItem>.shownInGallery(decisions: Map<Long, Decision>): List<MediaItem> =
    if (decisions.none { it.value == Decision.TRASH }) this else filter { decisions[it.id] != Decision.TRASH }

/** The same rule over months; a month left with nothing is dropped. */
@JvmName("sectionsShownInGallery")
fun List<MonthSection>.shownInGallery(decisions: Map<Long, Decision>): List<MonthSection> =
    mapNotNull { section ->
        val shown = section.items.shownInGallery(decisions)
        if (shown.isEmpty()) null else MonthSection(section.month, shown)
    }

/** What the Favoritas grid shows: only what is still a favourite, so taking an item out of the favourites makes it leave. */
fun List<MediaItem>.onlyFavorites(favorites: Set<Long>): List<MediaItem> = filter { it.id in favorites }

/** The same rule over months; a month left with nothing is dropped. */
@JvmName("sectionsOnlyFavorites")
fun List<MonthSection>.onlyFavorites(favorites: Set<Long>): List<MonthSection> =
    mapNotNull { section ->
        val shown = section.items.onlyFavorites(favorites)
        if (shown.isEmpty()) null else MonthSection(section.month, shown)
    }
