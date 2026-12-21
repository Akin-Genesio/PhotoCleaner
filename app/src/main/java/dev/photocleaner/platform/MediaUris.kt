// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.platform

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.MediaType

/**
 * Address of a photo or video in the gallery. Images and videos live in separate MediaStore
 * collections, so the type is needed to build it. Ids come from the same underlying table, so an
 * image id and a video id never coincide on the phone's main storage.
 */
fun mediaUri(type: MediaType, id: Long): Uri = ContentUris.withAppendedId(
    when (type) {
        MediaType.IMAGE -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        MediaType.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    },
    id,
)

/** Built on access so the domain model stays free of Android framework calls. */
val MediaItem.uri: Uri get() = mediaUri(type, id)
