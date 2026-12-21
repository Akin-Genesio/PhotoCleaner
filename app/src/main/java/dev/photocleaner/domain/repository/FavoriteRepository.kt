// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.repository

import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.write.WriteCoordinator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The favourites, which are the system's own mark (`IS_FAVORITE`), so the phone's gallery sees them too. Marking
 * never moves a file: a favourite stays in its folder, its categories and its album, and also shows in "Favoritas".
 */
interface FavoriteRepository {
    /** The ids the system marks as favourites, as of the last [refresh] or confirmed write. */
    val favorites: StateFlow<Set<Long>>

    /** The writes this repository starts; a screen shows the system's confirmation for each request they hand out. */
    val writes: WriteCoordinator

    /** Reads the system's marks again: another app may have changed them. */
    suspend fun refresh()

    /**
     * Marks or unmarks [items]. What already is as asked is left alone. The change shows in [favorites] once the
     * system confirms it, which is at once when the app manages media and after the Android dialog otherwise.
     */
    fun set(items: List<MediaItem>, favorite: Boolean)

    /** The heart: takes [items] out of the favourites when they all are one, otherwise adds them all. */
    fun toggle(items: List<MediaItem>) {
        if (items.isEmpty()) return
        set(items, favorite = !items.all { it.id in favorites.value })
    }
}

/** No favourites at all, and nothing to write: what a screen or repository built without them sees. */
object NoFavorites : FavoriteRepository {
    override val favorites: StateFlow<Set<Long>> = MutableStateFlow(emptySet())
    override val writes = WriteCoordinator(settle = { _, _ -> emptyList() })
    override suspend fun refresh() = Unit
    override fun set(items: List<MediaItem>, favorite: Boolean) = Unit
}
