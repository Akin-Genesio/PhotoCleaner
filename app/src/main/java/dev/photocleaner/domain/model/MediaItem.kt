// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

/** One photo or video from the device gallery. Only metadata is held; pixels are loaded on demand. */
data class MediaItem(
    val id: Long,
    val dateTakenMillis: Long,
    val sizeBytes: Long,
    val mimeType: String?,
    val bucketName: String?,
    /** Folder inside the volume, e.g. `DCIM/Camera/`. Used to recognise categories such as WhatsApp. */
    val relativePath: String? = null,
    val type: MediaType = MediaType.IMAGE,
    /** Length of a video; 0 for photos. */
    val durationMillis: Long = 0,
    /** Pixels; 0 when the phone never recorded them. */
    val width: Int = 0,
    val height: Int = 0,
    /**
     * False when [dateTakenMillis] had to be taken from the date the file was added (WhatsApp images
     * and the like carry no capture date). Only a real capture date says when a shot was taken.
     */
    val hasRealDateTaken: Boolean = false,
    /** The file name, e.g. `IMG_0001.jpg`; null when the system did not say. */
    val displayName: String? = null,
) {
    val pixels: Long get() = width.toLong() * height
    val isVideo: Boolean get() = type == MediaType.VIDEO
}
