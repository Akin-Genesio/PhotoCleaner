// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.repository

import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.MediaType
import java.io.InputStream
import java.io.OutputStream

interface MediaSource {
    /** Every photo and video on the device, newest first. */
    suspend fun loadMedia(): List<MediaItem>

    /** The ids of everything the system marks as a favourite, photos and videos. */
    suspend fun favoriteIds(): Set<Long>

    /** Which of [ids] still exist in the gallery; the rest were deleted, here or by another app. */
    suspend fun existingIds(ids: Collection<Long>): Set<Long>

    /** How many photos and videos were added to the phone after [seconds] (epoch seconds), counted without loading them. */
    suspend fun countAddedSince(seconds: Long): Int

    /** The bytes of a gallery file, to read once and close; null when it cannot be opened. */
    suspend fun open(type: MediaType, id: Long): InputStream?

    /**
     * Adds a new file to the gallery in [relativePath], filled by [write], and returns its id; null when the system
     * refuses. The file is hidden from other apps until [write] is done.
     */
    suspend fun insert(
        type: MediaType,
        name: String,
        mimeType: String?,
        dateTakenMillis: Long,
        relativePath: String,
        write: suspend (OutputStream) -> Unit,
    ): Long?
}
