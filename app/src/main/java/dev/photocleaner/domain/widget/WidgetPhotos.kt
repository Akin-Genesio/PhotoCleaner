// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.widget

import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.PhotoOfTheDay
import dev.photocleaner.domain.model.WidgetSource
import dev.photocleaner.domain.model.pickPhoto
import dev.photocleaner.domain.model.widgetPool
import dev.photocleaner.domain.repository.AlbumRepository
import dev.photocleaner.domain.repository.FavoriteRepository
import dev.photocleaner.domain.repository.MediaRepository
import dev.photocleaner.domain.repository.WidgetSettings
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import kotlin.random.Random

/**
 * The photo of the day, behind one place: which photo the widget shows today, drawn from where the user chose. It
 * keeps the day's photo until the day changes or the user asks for another, and hides how the pool is built.
 */
class WidgetPhotos(
    private val media: MediaRepository,
    private val favorites: FavoriteRepository,
    private val albums: AlbumRepository,
    private val settings: WidgetSettings,
    private val today: () -> LocalDate = { LocalDate.now() },
    private val random: Random = Random.Default,
) {

    /** The photos [source] allows now (the user's choice when null), for the count on the setup screen. */
    suspend fun pool(source: WidgetSource? = null): List<MediaItem> {
        favorites.refresh()
        albums.refresh()
        return widgetPool(
            items = media.loadAll(MediaFilter.All),
            decisions = media.observeDecisions().first(),
            source = source ?: settings.source(),
            favorites = favorites.favorites.value,
            albums = albums.albums.value,
        )
    }

    /** The photo to show: today's, drawn first if it is a new day, [force]d, or the old one is gone. Null when there is none. */
    suspend fun refresh(force: Boolean = false): MediaItem? {
        val pool = pool()
        val current = settings.current()
        if (!force && current?.day == today()) pool.firstOrNull { it.id == current.id }?.let { return it }
        return draw(pool, excludeId = current?.id)
    }

    /** Sends the photo on show to the trash and draws another, which is returned. One look at the gallery serves both. */
    suspend fun trashCurrent(): MediaItem? {
        val pool = pool()
        val shownId = settings.current()?.id
        val shown = pool.firstOrNull { it.id == shownId }
        if (shown != null) media.decideAll(listOf(shown), Decision.TRASH)
        return draw(pool.filter { it.id != shown?.id }, excludeId = shownId)
    }

    /** Picks a photo of [pool] other than [excludeId] and makes it the photo of the day. */
    private suspend fun draw(pool: List<MediaItem>, excludeId: Long?): MediaItem? =
        pickPhoto(pool, excludeId, random)?.also { settings.setCurrent(PhotoOfTheDay(it.id, today())) }
}
