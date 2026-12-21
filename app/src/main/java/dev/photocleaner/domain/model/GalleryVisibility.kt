// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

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

/** What a Favoritas or album grid shows: only what is still in [ids], so taking an item out of them makes it leave. */
fun List<MediaItem>.onlyIn(ids: Set<Long>): List<MediaItem> = filter { it.id in ids }

/** The same rule over months; a month left with nothing is dropped. */
@JvmName("sectionsOnlyIn")
fun List<MonthSection>.onlyIn(ids: Set<Long>): List<MonthSection> =
    mapNotNull { section ->
        val shown = section.items.onlyIn(ids)
        if (shown.isEmpty()) null else MonthSection(section.month, shown)
    }
