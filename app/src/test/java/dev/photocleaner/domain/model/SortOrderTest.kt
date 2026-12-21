// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import dev.photocleaner.domain.repository.SortPreference
import dev.photocleaner.testing.photos
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class SortOrderTest {

    @Test
    fun `newest first keeps the list, oldest first turns it round`() {
        val list = listOf(3, 2, 1)

        assertEquals(listOf(3, 2, 1), list.inOrder(SortOrder.NewestFirst))
        assertEquals(listOf(1, 2, 3), list.inOrder(SortOrder.OldestFirst))
    }

    @Test
    fun `each order has the other as its opposite`() {
        assertEquals(SortOrder.OldestFirst, SortOrder.NewestFirst.other)
        assertEquals(SortOrder.NewestFirst, SortOrder.OldestFirst.other)
    }

    @Test
    fun `months follow the order, and items keep the order they were given`() {
        val day = 86_400_000L
        // Newest first, as the gallery returns them: ids 3 and 2 in January, id 1 in December.
        val items = listOf(
            photos(3).single().copy(dateTakenMillis = 40 * day),
            photos(2).single().copy(dateTakenMillis = 35 * day),
            photos(1).single().copy(dateTakenMillis = 5 * day),
        )

        val newest = sectionsByMonth(items, ZoneOffset.UTC)
        val oldest = sectionsByMonth(items.inOrder(SortOrder.OldestFirst), ZoneOffset.UTC)

        assertEquals(2, newest.size)
        assertEquals(newest.map { it.month }.reversed(), oldest.map { it.month })
        assertEquals(listOf(3L, 2L), newest.first().items.map { it.id })
        assertEquals(listOf(2L, 3L), oldest.last().items.map { it.id })
    }

    @Test
    fun `the preference switches, tells everyone and saves each choice`() {
        val saved = mutableListOf<SortOrder>()
        val preference = SortPreference(SortOrder.NewestFirst) { saved += it }

        preference.toggle()
        assertEquals(SortOrder.OldestFirst, preference.order.value)
        preference.toggle()

        assertEquals(SortOrder.NewestFirst, preference.order.value)
        assertEquals(listOf(SortOrder.OldestFirst, SortOrder.NewestFirst), saved)
    }
}
