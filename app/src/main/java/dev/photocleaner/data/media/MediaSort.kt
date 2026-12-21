// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data.media

import dev.photocleaner.domain.model.MediaItem

/**
 * Newest first by the date the photo carries: the date taken, or the date added when the phone never
 * recorded one. Among equals the higher id (the more recently indexed) comes first.
 *
 * This has to happen here and not in the MediaStore query: `ORDER BY datetaken DESC` puts photos with
 * no date taken last, and on a real phone that is most of them (WhatsApp images carry no EXIF date),
 * so they would always come after every camera photo, however old.
 */
fun List<MediaItem>.newestFirst(): List<MediaItem> =
    sortedWith(compareByDescending<MediaItem> { it.dateTakenMillis }.thenByDescending { it.id })
