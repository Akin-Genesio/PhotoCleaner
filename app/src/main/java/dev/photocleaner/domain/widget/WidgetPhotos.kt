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
        val kept = current?.takeIf { !force && it.day == today() }?.let { c -> pool.firstOrNull { it.id == c.id } }
        if (kept != null) return kept
        val picked = pickPhoto(pool, excludeId = current?.id, random) ?: return null
        settings.setCurrent(PhotoOfTheDay(picked.id, today()))
        return picked
    }

    /** The photo on show without drawing a new one, or null when there is none to show. */
    suspend fun current(): MediaItem? {
        val id = settings.current()?.id ?: return null
        return pool().firstOrNull { it.id == id }
    }

    /** Sends the photo on show to the trash and draws another, which is returned. */
    suspend fun trashCurrent(): MediaItem? {
        current()?.let { media.decideAll(listOf(it), Decision.TRASH) }
        return refresh(force = true)
    }
}
