package dev.photocleaner.data

import dev.photocleaner.model.Category
import dev.photocleaner.model.MediaItem
import dev.photocleaner.testing.photo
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
}
