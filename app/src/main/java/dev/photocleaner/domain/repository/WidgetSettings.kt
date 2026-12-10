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

/** Settings that are never saved: what a test or a screen built without a store sees. */
class InMemoryWidgetSettings(
    private var source: WidgetSource = WidgetSource(),
    private var current: PhotoOfTheDay? = null,
) : WidgetSettings {
    override suspend fun source() = source
    override suspend fun setSource(source: WidgetSource) { this.source = source }
    override suspend fun current() = current
    override suspend fun setCurrent(photo: PhotoOfTheDay) { current = photo }
}
