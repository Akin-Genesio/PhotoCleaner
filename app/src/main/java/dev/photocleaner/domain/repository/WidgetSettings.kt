// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.repository

import dev.photocleaner.domain.model.PhotoOfTheDay
import dev.photocleaner.domain.model.WidgetSource

/** What the widget remembers: where its photos come from, and the photo it shows today. */
interface WidgetSettings {
    suspend fun source(): WidgetSource

    suspend fun setSource(source: WidgetSource)

    /** The photo on show, or null before the first draw. */
    suspend fun current(): PhotoOfTheDay?

    suspend fun setCurrent(photo: PhotoOfTheDay)
}
