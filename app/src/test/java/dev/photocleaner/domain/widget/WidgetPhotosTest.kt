// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.widget

import dev.photocleaner.data.AlbumRepositoryImpl
import dev.photocleaner.data.FavoriteRepositoryImpl
import dev.photocleaner.data.MediaRepositoryImpl
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.WidgetSource
import dev.photocleaner.testing.InMemoryWidgetSettings
import dev.photocleaner.testing.FakeAlbumDao
import dev.photocleaner.testing.FakeDecisionDao
import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.photos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.random.Random

class WidgetPhotosTest {

    private val source = FakeMediaSource(photos(1, 2, 3))
    private val dao = FakeDecisionDao()
    private val favorites = FavoriteRepositoryImpl(source)
    private val albums = AlbumRepositoryImpl(FakeAlbumDao())
    private val media = MediaRepositoryImpl(
        source, dao, favorites = favorites, albums = albums, clock = { 7L }, zone = { ZoneOffset.UTC }, computation = Dispatchers.Unconfined,
    )
    private val settings = InMemoryWidgetSettings(WidgetSource(all = true))
    private var day = LocalDate.of(2026, 12, 9)

    private fun photosOfTheDay(seed: Int = 1) = WidgetPhotos(media, favorites, albums, settings, today = { day }, random = Random(seed))

    @Test
    fun `the first draw picks a photo and remembers it for the day`() = runBlocking {
        val widget = photosOfTheDay()

        val first = widget.refresh()!!

        assertEquals(first.id, settings.current()?.id)
        repeat(5) { assertEquals(first.id, widget.refresh()?.id) } // the same all day
    }

    @Test
    fun `a new day draws another photo`() = runBlocking {
        val widget = photosOfTheDay()
        val first = widget.refresh()!!

        day = day.plusDays(1)

        assertNotEquals(first.id, widget.refresh()?.id)
    }

    @Test
    fun `forcing draws another photo even on the same day`() = runBlocking {
        val widget = photosOfTheDay()
        val first = widget.refresh()!!

        assertNotEquals(first.id, widget.refresh(force = true)?.id)
    }

    @Test
    fun `a photo that left the pool is replaced even on the same day`() = runBlocking {
        val widget = photosOfTheDay()
        val first = widget.refresh()!!
        dao.rows[first.id] = dao.rows[first.id] ?: run { media.decideAll(listOf(first), Decision.TRASH); dao.rows.getValue(first.id) }

        val next = widget.refresh()

        assertNotEquals(first.id, next?.id)
    }

    @Test
    fun `trashing the photo on show sends it to the trash and shows another`() = runBlocking {
        val widget = photosOfTheDay()
        val first = widget.refresh()!!

        val next = widget.trashCurrent()

        assertEquals(Decision.TRASH, dao.rows[first.id]?.decision)
        assertNotEquals(first.id, next?.id)
        assertEquals(next?.id, settings.current()?.id)
    }

    @Test
    fun `an empty source shows nothing`() = runBlocking {
        settings.setSource(WidgetSource(all = false, categories = emptySet()))

        assertNull(photosOfTheDay().refresh())
        assertEquals(0, photosOfTheDay().pool().size)
    }

    @Test
    fun `trashing never draws the photo just removed, and with none on show trashes nothing`() = runBlocking {
        val widget = photosOfTheDay()

        assertNotNull(widget.trashCurrent()) // nothing was on show: a photo is drawn, none is trashed
        assertEquals(0, dao.rows.values.count { it.decision == Decision.TRASH })

        repeat(2) {
            val shown = settings.current()!!.id
            val next = widget.trashCurrent()
            assertEquals(Decision.TRASH, dao.rows[shown]?.decision)
            assertNotEquals(shown, next?.id)
        }
    }

    @Test
    fun `trashing the last photo of the pool leaves nothing to show`() = runBlocking {
        settings.setSource(WidgetSource(all = true))
        val widget = photosOfTheDay()
        widget.refresh()
        widget.trashCurrent()
        widget.trashCurrent()

        assertNull(widget.trashCurrent())
    }
}
