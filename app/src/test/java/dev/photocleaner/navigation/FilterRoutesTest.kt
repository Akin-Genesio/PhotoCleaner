// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.navigation

import dev.photocleaner.domain.model.Category
import dev.photocleaner.domain.model.MediaFilter
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.YearMonth

class FilterRoutesTest {

    @Test
    fun `route arguments round trip`() {
        val filters = listOf(MediaFilter.All) +
            Category.entries.map { MediaFilter.InCategory(it) } +
            MediaFilter.Month(YearMonth.of(2024, 3))

        filters.forEach { assertEquals(it, mediaFilterFromRoute(it.toRouteArg())) }
        assertEquals("all", MediaFilter.All.toRouteArg())
        assertEquals("cat-whatsapp", MediaFilter.InCategory(Category.WhatsApp).toRouteArg())
        assertEquals("month-2024-03", MediaFilter.Month(YearMonth.of(2024, 3)).toRouteArg())
    }

    @Test
    fun `an unrecognised route argument falls back to all`() {
        listOf(null, "", "garbage", "cat-unknown", "month-xyz", "month-2024-13").forEach {
            assertEquals("for $it", MediaFilter.All, mediaFilterFromRoute(it))
        }
    }

    @Test
    fun `the videos category round trips through the route`() {
        val videos = MediaFilter.InCategory(Category.Videos)

        assertEquals("cat-videos", videos.toRouteArg())
        assertEquals(videos, mediaFilterFromRoute("cat-videos"))
    }

    @Test
    fun `route text for every category is its lowercase name, as it always was`() {
        assertEquals(
            listOf("camera", "whatsapp", "instagram", "screenshots", "downloads", "videos"),
            Category.entries.map { it.name.lowercase() },
        )
    }

    @Test
    fun `the favourites round trip through the route`() {
        assertEquals("favorites", MediaFilter.Favorites.toRouteArg())
        assertEquals(MediaFilter.Favorites, mediaFilterFromRoute("favorites"))
    }

    @Test
    fun `an album round trips through the route, whatever is in its name`() {
        for (name in listOf("Viagem", "Viagem 2026", "Férias de verão — ñ", "100% ok & mais")) {
            val filter = MediaFilter.InAlbum(name)

            assertEquals("for $name", filter, mediaFilterFromRoute(filter.toRouteArg()))
        }
    }

    @Test
    fun `a mangled album route falls back to everything`() {
        assertEquals(MediaFilter.All, mediaFilterFromRoute("album-"))
        assertEquals(MediaFilter.All, mediaFilterFromRoute("album-xyz"))
        assertEquals(MediaFilter.All, mediaFilterFromRoute("album-abc")) // odd length
    }
}
