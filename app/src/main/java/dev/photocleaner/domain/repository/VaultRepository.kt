// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.repository

import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.VaultItem
import kotlinx.coroutines.flow.Flow

/**
 * The vault: copies of photos and videos in the app's private storage, which the gallery and other apps cannot see.
 * Putting an item in is a copy first and a deletion of the original second (some apps' files, like WhatsApp's, cannot
 * be moved by another app, only read and deleted), so an item is in the vault for good only once its original is gone.
 */
interface VaultRepository {
    /** What is in the vault, newest first. Copies still waiting for their original to be deleted are not listed. */
    val items: Flow<List<VaultItem>>

    /**
     * Copies [items] into the vault, checking each copy byte for byte against what was read, and returns the ones that
     * were copied. Nothing is deleted: the caller asks for the originals' deletion and then calls [settle].
     */
    suspend fun copyIn(items: List<MediaItem>): List<MediaItem>

    /**
     * Decides every copy made for the originals in [originalIds]: a copy whose original is gone is kept (and the
     * original's review decision forgotten), one whose original is still there is thrown away. Returns the ids of the
     * originals that are gone.
     */
    suspend fun settle(originalIds: Collection<Long>): Set<Long>

    /** [settle] for every copy left unfinished, such as after the app was stopped in the middle of a move. */
    suspend fun recover()

    /** Puts the items back in the gallery (as new files) and takes them out of the vault. Returns how many went back. */
    suspend fun restore(uuids: Collection<String>): Int

    /** Deletes the items from the vault for good. */
    suspend fun deleteForever(uuids: Collection<String>)

    /** Where the vault item's file is, for showing it. */
    fun pathOf(item: VaultItem): String
}
