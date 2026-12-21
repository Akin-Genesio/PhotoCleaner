// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import dev.photocleaner.testing.photo
import dev.photocleaner.testing.video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

/** Folder names below are the real ones found on the user's phone. */
class MediaFilterTest {

    private fun categories(path: String?, album: String? = null) = categoriesOf(photo(1, path, album))

    private fun assertIn(category: Category, path: String?, album: String? = null) =
        assertTrue("$path should be $category", category in categories(path, album))

    private fun assertNotIn(category: Category, path: String?, album: String? = null) =
        assertFalse("$path should not be $category", category in categories(path, album))

    private fun at(iso: String) = Instant.parse(iso).toEpochMilli()

    @Test
    fun `all accepts everything`() {
        assertTrue(MediaFilter.All.matches(photo(1, "Anything/"), ZoneOffset.UTC))
        assertTrue(MediaFilter.All.matches(photo(2, null), ZoneOffset.UTC))
    }

    @Test
    fun `screenshots are found in both folders and rejected elsewhere`() {
        assertIn(Category.Screenshots, "DCIM/Screenshots/")
        assertIn(Category.Screenshots, "Pictures/Screenshots/")
        assertIn(Category.Screenshots, "dcim/screenshots/")
        assertIn(Category.Screenshots, null, album = "Screenshots")
        assertNotIn(Category.Screenshots, "Pictures/Screenshots2/")
        assertNotIn(Category.Screenshots, "DCIM/Camera/")
    }

    @Test
    fun `whatsapp covers the new and the old folders, documents and pictures`() {
        assertIn(Category.WhatsApp, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/")
        assertIn(Category.WhatsApp, "WhatsApp/Media/WhatsApp Images/")
        assertIn(Category.WhatsApp, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents/")
        assertIn(Category.WhatsApp, "WhatsApp/Media/WhatsApp Documents/")
        assertIn(Category.WhatsApp, "Pictures/WhatsApp/")
        assertIn(Category.WhatsApp, "Pictures/Whatsapp/")
        assertNotIn(Category.WhatsApp, "DCIM/Camera/")
    }

    @Test
    fun `instagram is recognised by its folder`() {
        assertIn(Category.Instagram, "Pictures/Instagram/")
        assertNotIn(Category.Instagram, "Pictures/")
    }

    @Test
    fun `downloads only counts the first folder`() {
        assertIn(Category.Downloads, "Download/")
        assertIn(Category.Downloads, "download/")
        assertIn(Category.Downloads, "Downloads/")
        assertNotIn(Category.Downloads, "Pictures/Download-backup/")
        assertNotIn(Category.Downloads, "Android/media/Download/")
    }

    @Test
    fun `camera accepts both spellings and rejects look-alikes`() {
        assertIn(Category.Camera, "DCIM/Camera/")
        assertIn(Category.Camera, "dcim/Camera/")
        assertIn(Category.Camera, null, album = "Camera")
        assertNotIn(Category.Camera, "DCIM/OpenCamera/")
        assertNotIn(Category.Camera, "DCIM/")
        assertNotIn(Category.Camera, "Pictures/")
        assertNotIn(Category.Camera, "Pictures/Camera/")
    }

    @Test
    fun `a photo can belong to more than one category`() {
        assertEquals(setOf(Category.Downloads, Category.Instagram), categories("Download/Instagram/"))
    }

    @Test
    fun `a photo outside every category belongs to none`() {
        assertTrue(categories("Pictures/").isEmpty())
        assertTrue(categories("Photo Editor/").isEmpty())
    }

    @Test
    fun `month boundaries follow the zone`() {
        val march = MediaFilter.Month(YearMonth.of(2024, 3))
        val april = MediaFilter.Month(YearMonth.of(2024, 4))
        val lastSecondOfMarch = photo(1, null, takenMillis = at("2024-03-31T23:59:59Z"))
        val firstSecondOfApril = photo(2, null, takenMillis = at("2024-04-01T00:00:00Z"))

        assertTrue(march.matches(lastSecondOfMarch, ZoneOffset.UTC))
        assertFalse(april.matches(lastSecondOfMarch, ZoneOffset.UTC))
        assertTrue(april.matches(firstSecondOfApril, ZoneOffset.UTC))
        assertFalse(march.matches(firstSecondOfApril, ZoneOffset.UTC))
    }

    @Test
    fun `the same instant can fall in another month in another zone`() {
        val saoPaulo = ZoneId.of("America/Sao_Paulo") // UTC-3
        val onApril1stAt01Utc = photo(1, null, takenMillis = at("2024-04-01T01:00:00Z"))

        assertTrue(MediaFilter.Month(YearMonth.of(2024, 3)).matches(onApril1stAt01Utc, saoPaulo))
        assertTrue(MediaFilter.Month(YearMonth.of(2024, 4)).matches(onApril1stAt01Utc, ZoneOffset.UTC))
    }

    @Test
    fun `videos are recognised by their type, in any folder`() {
        assertTrue(Category.Videos in categoriesOf(video(1, relativePath = "Movies/Instagram/")))
        assertTrue(Category.Videos in categoriesOf(video(2, relativePath = null)))
        assertTrue(Category.Videos in categoriesOf(video(3, relativePath = "Pictures/Cobli Cam/")))
        assertFalse(Category.Videos in categoriesOf(photo(4, "Movies/Instagram/")))
    }

    @Test
    fun `a video also belongs to the category of its folder`() {
        val whatsappVideo = video(1, relativePath = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video/")

        assertEquals(setOf(Category.WhatsApp, Category.Videos), categoriesOf(whatsappVideo))
        assertEquals(setOf(Category.Instagram, Category.Videos), categoriesOf(video(2, relativePath = "Movies/Instagram/")))
    }

    @Test
    fun `everything accepts both photos and videos`() {
        assertTrue(MediaFilter.All.matches(photo(1, "DCIM/Camera/"), ZoneOffset.UTC))
        assertTrue(MediaFilter.All.matches(video(2, relativePath = "DCIM/Camera/"), ZoneOffset.UTC))
    }

    @Test
    fun `a month filter counts videos too`() {
        val taken = Instant.parse("2024-03-10T12:00:00Z").toEpochMilli()

        assertTrue(MediaFilter.Month(YearMonth.of(2024, 3)).matches(video(1, takenMillis = taken), ZoneOffset.UTC))
    }

    @Test
    fun `favourites gathers every favourite wherever it is`() {
        val camera = photo(1, "DCIM/Camera/")
        val album = photo(2, "Pictures/PhotoCleaner/Viagem/")
        val other = photo(3, "DCIM/Camera/")
        val favorites = setOf(1L, 2L)

        assertEquals(listOf(1L, 2L), listOf(camera, album, other).filter { MediaFilter.Favorites.matches(it, ZoneOffset.UTC, favorites) }.map { it.id })
    }

    @Test
    fun `a favourite stays in its category, its folder and everything`() {
        val camera = photo(1, "DCIM/Camera/")
        val favorites = setOf(1L)

        assertTrue(MediaFilter.All.matches(camera, ZoneOffset.UTC, favorites))
        assertTrue(MediaFilter.InCategory(Category.Camera).matches(camera, ZoneOffset.UTC, favorites))
        assertTrue(MediaFilter.Favorites.matches(camera, ZoneOffset.UTC, favorites))
    }

    @Test
    fun `without any favourite the favourites filter matches nothing`() {
        assertEquals(false, MediaFilter.Favorites.matches(photo(1, "DCIM/Camera/"), ZoneOffset.UTC))
    }
}
