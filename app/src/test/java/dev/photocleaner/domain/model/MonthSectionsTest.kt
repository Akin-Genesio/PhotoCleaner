// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import dev.photocleaner.testing.photo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

class MonthSectionsTest {

    private fun at(iso: String) = Instant.parse(iso).toEpochMilli()

    @Test
    fun `groups by month, newest month first, keeping the order inside a month`() {
        val items = listOf(
            photo(5, null, takenMillis = at("2024-05-20T12:00:00Z")),
            photo(4, null, takenMillis = at("2024-05-02T12:00:00Z")),
            photo(3, null, takenMillis = at("2024-03-30T12:00:00Z")),
            photo(2, null, takenMillis = at("2023-12-31T12:00:00Z")),
        )

        val sections = sectionsByMonth(items, ZoneOffset.UTC)

        assertEquals(listOf(YearMonth.of(2024, 5), YearMonth.of(2024, 3), YearMonth.of(2023, 12)), sections.map { it.month })
        assertEquals(listOf(5L, 4L), sections[0].items.map { it.id })
        assertEquals(listOf(3L), sections[1].items.map { it.id })
    }

    @Test
    fun `a month is decided in the given zone`() {
        val onApril1stAt01Utc = photo(1, null, takenMillis = at("2024-04-01T01:00:00Z"))

        val utc = sectionsByMonth(listOf(onApril1stAt01Utc), ZoneOffset.UTC)
        val saoPaulo = sectionsByMonth(listOf(onApril1stAt01Utc), ZoneId.of("America/Sao_Paulo")) // UTC-3

        assertEquals(YearMonth.of(2024, 4), utc.single().month)
        assertEquals(YearMonth.of(2024, 3), saoPaulo.single().month)
    }

    @Test
    fun `items of the same month that are not next to each other still share a section`() {
        val items = listOf(
            photo(3, null, takenMillis = at("2024-05-20T12:00:00Z")),
            photo(2, null, takenMillis = at("2024-04-20T12:00:00Z")),
            photo(1, null, takenMillis = at("2024-05-01T12:00:00Z")),
        )

        val sections = sectionsByMonth(items, ZoneOffset.UTC)

        assertEquals(2, sections.size)
        assertEquals(listOf(3L, 1L), sections.first().items.map { it.id })
    }

    @Test
    fun `no items, no sections`() {
        assertTrue(sectionsByMonth(emptyList(), ZoneOffset.UTC).isEmpty())
    }
}
