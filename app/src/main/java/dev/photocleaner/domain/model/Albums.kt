// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

/**
 * An album as the app keeps it: a name, the items put in it and the one chosen as its cover. Nothing is moved or
 * copied: an album only lists items, so one item can be in several albums and stays in its folder and categories.
 */
data class AlbumRecord(val name: String, val coverId: Long?, val members: Set<Long>)

/**
 * An album as the home screen and the album sheet list it.
 *
 * @property total items in the album that are still in the gallery and not in the trash.
 * @property pending of those, the ones without a decision yet.
 * @property cover the item whose picture stands for the album; null while the album is empty.
 */
data class AlbumSummary(val name: String, val total: Int, val pending: Int, val cover: MediaItem?)

/**
 * The albums as [records] describe them, counting only what is shown: items that still exist ([items], newest first,
 * as the gallery returns them) and are not in the trash. The cover is the one the user picked while it is still
 * shown, otherwise the newest item. Sorted by name; an empty album stays, so the user can fill it later.
 */
fun albumsOf(items: List<MediaItem>, decisions: Map<Long, Decision>, records: List<AlbumRecord>): List<AlbumSummary> =
    records.map { record ->
        val shown = items.filter { it.id in record.members && decisions[it.id] != Decision.TRASH }
        AlbumSummary(
            name = record.name,
            total = shown.size,
            pending = shown.count { it.id !in decisions },
            cover = shown.firstOrNull { it.id == record.coverId } ?: shown.firstOrNull(),
        )
    }.sortedBy { it.name.lowercase() }
