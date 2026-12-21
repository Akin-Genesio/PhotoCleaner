// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import dev.photocleaner.domain.model.Category
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.testing.photo
import dev.photocleaner.testing.video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset

class GalleryStatsTest {

    private fun at(iso: String) = Instant.parse(iso).toEpochMilli()

    private val gallery = listOf(
        photo(1, "DCIM/Camera/", takenMillis = at("2026-12-05T12:00:00Z")),
        photo(2, "DCIM/Camera/", takenMillis = at("2026-12-01T12:00:00Z")),
        photo(3, "WhatsApp/Media/WhatsApp Images/", takenMillis = at("2026-11-15T12:00:00Z")),
        photo(4, "Pictures/Screenshots/", takenMillis = at("2025-03-02T12:00:00Z")),
        photo(5, "Pictures/", takenMillis = at("2025-03-03T12:00:00Z")),
    )

    private fun stats(decided: Set<Long> = emptySet(), items: List<MediaItem> = gallery) =
        computeGalleryStats(items, decided, ZoneOffset.UTC)

    @Test
    fun `totals and pending for all photos, with decided ones discounted`() {
        assertEquals(Stat(total = 5, pending = 5), stats().all)
        assertEquals(Stat(total = 5, pending = 3), stats(decided = setOf(1, 3)).all)
    }

    @Test
    fun `each month has a cover, the first item of it in the order given (newest first)`() {
        val covers = stats().monthCovers

        assertEquals(1L, covers[YearMonth.of(2026, 12)]?.id)
        assertEquals(3L, covers[YearMonth.of(2026, 11)]?.id)
        assertEquals(4L, covers[YearMonth.of(2025, 3)]?.id)
    }

    @Test
    fun `each category counts its own photos`() {
        val categories = stats(decided = setOf(1, 3)).categories

        assertEquals(Stat(total = 2, pending = 1), categories[Category.Camera])
        assertEquals(Stat(total = 1, pending = 0), categories[Category.WhatsApp])
        assertEquals(Stat(total = 1, pending = 1), categories[Category.Screenshots])
    }

    @Test
    fun `categories without photos are absent and the rest keep the home screen order`() {
        val categories = stats().categories

        assertEquals(listOf(Category.Camera, Category.WhatsApp, Category.Screenshots), categories.keys.toList())
    }

    @Test
    fun `a photo in two categories counts in both`() {
        val categories = stats(items = listOf(photo(1, "Download/Instagram/"))).categories

        assertEquals(Stat(1, 1), categories[Category.Downloads])
        assertEquals(Stat(1, 1), categories[Category.Instagram])
    }

    @Test
    fun `months are listed newest first with their counts`() {
        val months = stats(decided = setOf(1, 3)).months

        assertEquals(
            listOf(
                MonthStat(YearMonth.of(2026, 12), total = 2, pending = 1),
                MonthStat(YearMonth.of(2026, 11), total = 1, pending = 0),
                MonthStat(YearMonth.of(2025, 3), total = 2, pending = 2), // photos 4 and 5, none decided
            ),
            months,
        )
    }

    @Test
    fun `months are grouped under their year, newest year first`() {
        val grouped = stats().months.groupedByYear()

        assertEquals(listOf(2026, 2025), grouped.map { it.first })
        assertEquals(listOf(YearMonth.of(2026, 12), YearMonth.of(2026, 11)), grouped[0].second.map { it.month })
        assertEquals(listOf(YearMonth.of(2025, 3)), grouped[1].second.map { it.month })
    }

    @Test
    fun `an empty gallery has nothing to show`() {
        val empty = stats(items = emptyList())

        assertEquals(Stat(0, 0), empty.all)
        assertTrue(empty.categories.isEmpty())
        assertTrue(empty.months.isEmpty())
    }

    @Test
    fun `videos count in everything, in their folder's category, in Videos and in their month`() {
        val items = listOf(
            photo(1, "WhatsApp/Media/WhatsApp Images/", takenMillis = at("2026-12-05T12:00:00Z")),
            video(2, relativePath = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video/", takenMillis = at("2026-12-06T12:00:00Z")),
            video(3, relativePath = "Movies/Instagram/", takenMillis = at("2026-11-01T12:00:00Z")),
        )

        val stats = stats(decided = setOf(2), items = items)

        assertEquals(Stat(total = 3, pending = 2), stats.all)
        assertEquals(Stat(total = 2, pending = 1), stats.categories[Category.WhatsApp]) // a photo and a video
        assertEquals(Stat(total = 1, pending = 1), stats.categories[Category.Instagram])
        assertEquals(Stat(total = 2, pending = 1), stats.categories[Category.Videos])
        assertEquals(
            listOf(MonthStat(YearMonth.of(2026, 12), total = 2, pending = 1), MonthStat(YearMonth.of(2026, 11), total = 1, pending = 1)),
            stats.months,
        )
    }

    @Test
    fun `the videos category is absent when there are no videos`() {
        assertEquals(null, stats().categories[Category.Videos])
    }
}
