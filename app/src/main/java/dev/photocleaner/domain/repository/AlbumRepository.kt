// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.repository

import dev.photocleaner.domain.model.AlbumRecord
import dev.photocleaner.domain.model.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The albums, which live only in the app, like the favourites in the "Favoritas" choice: an album lists items and
 * moves nothing, so an item stays in its folder and its categories (WhatsApp, Camera...), can be in several albums,
 * and works for photos of any app. The phone's own gallery does not show these albums.
 */
interface AlbumRepository {
    /** The albums as of the last [refresh] or change. */
    val albums: StateFlow<List<AlbumRecord>>

    /** Reads the albums again. */
    suspend fun refresh()

    /**
     * Puts [items] in the album called [name], which is made when it does not exist yet (a name that matches an
     * album, ignoring case, joins that album). [cover] is the picture of a new album; the first of [items] when null.
     */
    suspend fun add(name: String, items: List<MediaItem>, cover: Long? = null)

    /** Takes [items] out of the album. The files are untouched. */
    suspend fun remove(name: String, items: List<MediaItem>)

    /** Gives the album a new name, keeping its items and cover. */
    suspend fun rename(name: String, newName: String)

    /** Ends the album. The items in it are untouched, only the list goes. */
    suspend fun delete(name: String)

    /** Chooses the picture that stands for the album. */
    suspend fun setCover(name: String, mediaId: Long)
}

/** No albums: what a screen or repository built without them sees. */
object NoAlbumRepository : AlbumRepository {
    override val albums: StateFlow<List<AlbumRecord>> = MutableStateFlow(emptyList())
    override suspend fun refresh() = Unit
    override suspend fun add(name: String, items: List<MediaItem>, cover: Long?) = Unit
    override suspend fun remove(name: String, items: List<MediaItem>) = Unit
    override suspend fun rename(name: String, newName: String) = Unit
    override suspend fun delete(name: String) = Unit
    override suspend fun setCover(name: String, mediaId: Long) = Unit
}
