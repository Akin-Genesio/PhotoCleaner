// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import dev.photocleaner.testing.photo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.YearMonth

class GalleryVisibilityTest {

    private fun at(iso: String) = Instant.parse(iso).toEpochMilli()

    private val march = listOf(photo(3, null, takenMillis = at("2024-03-10T12:00:00Z")), photo(2, null, takenMillis = at("2024-03-05T12:00:00Z")))
    private val april = listOf(photo(1, null, takenMillis = at("2024-04-01T12:00:00Z")))
    private val items = april + march

    @Test
    fun `items in the trash are hidden, everything else stays`() {
        val decisions = mapOf(2L to Decision.TRASH, 3L to Decision.KEEP)

        assertEquals(listOf(1L, 3L), items.shownInGallery(decisions).map { it.id })
    }

    @Test
    fun `kept items stay, so they can be shown as reviewed`() {
        assertEquals(items, items.shownInGallery(mapOf(1L to Decision.KEEP, 2L to Decision.KEEP)))
    }

    @Test
    fun `with nothing in the trash the very same list comes back`() {
        assertSame(items, items.shownInGallery(mapOf(1L to Decision.KEEP)))
        assertSame(items, items.shownInGallery(emptyMap()))
    }

    @Test
    fun `a month with nothing left disappears, the others lose only the hidden items`() {
        val sections = listOf(MonthSection(YearMonth.of(2024, 4), april), MonthSection(YearMonth.of(2024, 3), march))

        val shown = sections.shownInGallery(mapOf(1L to Decision.TRASH, 2L to Decision.TRASH))

        assertEquals(listOf(YearMonth.of(2024, 3)), shown.map { it.month })
        assertEquals(listOf(3L), shown.single().items.map { it.id })
    }

    @Test
    fun `no decisions, no change in the sections either`() {
        val sections = listOf(MonthSection(YearMonth.of(2024, 3), march))

        assertEquals(sections, sections.shownInGallery(emptyMap()))
        assertTrue(emptyList<MonthSection>().shownInGallery(mapOf(1L to Decision.TRASH)).isEmpty())
    }
}
