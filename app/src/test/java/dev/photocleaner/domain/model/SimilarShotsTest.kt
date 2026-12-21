// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import dev.photocleaner.testing.burstPhoto
import dev.photocleaner.testing.photo
import dev.photocleaner.testing.video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

class SimilarShotsTest {

    private fun at(iso: String) = Instant.parse(iso).toEpochMilli()
    private val t0 = at("2024-05-10T12:00:00Z")

    private fun shot(id: Long, secondsAfter: Long) = burstPhoto(id, t0 + secondsAfter * 1000)

    private fun ids(groups: List<SimilarGroup>) = groups.map { g -> g.items.map { it.id } }

    @Test
    fun `shots up to ten seconds apart are one group, ten seconds exactly included`() {
        val groups = findSimilarGroups(listOf(shot(1, 0), shot(2, 10)), emptyMap())

        assertEquals(listOf(listOf(1L, 2L)), ids(groups))
    }

    @Test
    fun `a pause longer than ten seconds splits the groups`() {
        val groups = findSimilarGroups(listOf(shot(1, 0), shot(2, 10), shot(3, 20) .copy(dateTakenMillis = t0 + 20_001), shot(4, 25)), emptyMap())

        // 1-2 are 10 s apart (together); 3 is 10.001 s after 2 (apart); 3-4 are together.
        assertEquals(listOf(listOf(3L, 4L), listOf(1L, 2L)), ids(groups))
    }

    @Test
    fun `the chain follows the previous photo, not the first one`() {
        // 8 s between each, so the last is 24 s from the first but they are still one burst.
        val groups = findSimilarGroups(listOf(shot(1, 0), shot(2, 8), shot(3, 16), shot(4, 24)), emptyMap())

        assertEquals(listOf(listOf(1L, 2L, 3L, 4L)), ids(groups))
    }

    @Test
    fun `a photo alone is not a group`() {
        assertTrue(findSimilarGroups(listOf(shot(1, 0), shot(2, 60)), emptyMap()).isEmpty())
    }

    @Test
    fun `the input order does not matter, groups come newest first with their photos oldest first`() {
        val groups = findSimilarGroups(listOf(shot(4, 3600 + 5), shot(2, 5), shot(3, 3600), shot(1, 0)), emptyMap())

        assertEquals(listOf(listOf(3L, 4L), listOf(1L, 2L)), ids(groups))
    }

    @Test
    fun `videos, photos without a real date and photos in the trash are left out`() {
        val noRealDate = photo(5, "DCIM/Camera/", takenMillis = t0 + 2000) // taken from the age of the file
        val items = listOf(shot(1, 0), shot(2, 3), video(6, takenMillis = t0 + 4000), noRealDate, shot(3, 6))

        val groups = findSimilarGroups(items, mapOf(2L to Decision.TRASH))

        assertEquals(listOf(listOf(1L, 3L)), ids(groups))
    }

    @Test
    fun `kept photos stay in the group`() {
        val groups = findSimilarGroups(listOf(shot(1, 0), shot(2, 3)), mapOf(1L to Decision.KEEP))

        assertEquals(listOf(listOf(1L, 2L)), ids(groups))
    }

    @Test
    fun `a group that falls to one photo disappears`() {
        val groups = findSimilarGroups(listOf(shot(1, 0), shot(2, 3)), mapOf(2L to Decision.TRASH))

        assertTrue(groups.isEmpty())
    }

    @Test
    fun `a long series is cut into blocks and a single left over is dropped`() {
        val series = (1L..7L).map { shot(it, it) } // seven shots, one second apart

        val groups = findSimilarGroups(series, emptyMap(), maxGroupSize = 3)

        // blocks of 3, 3, and a lone 7th that is dropped; newest block first
        assertEquals(listOf(listOf(4L, 5L, 6L), listOf(1L, 2L, 3L)), ids(groups))
    }

    @Test
    fun `the summary counts groups and photos`() {
        val groups = findSimilarGroups(listOf(shot(1, 0), shot(2, 3), shot(3, 6), shot(4, 100), shot(5, 104)), emptyMap())

        assertEquals(SimilarStat(groups = 2, photos = 5), groups.stat())
    }

    @Test
    fun `a group is named after its first photo`() {
        assertEquals(1L, findSimilarGroups(listOf(shot(2, 3), shot(1, 0)), emptyMap()).single().key)
    }

    @Test
    fun `the day of a group is decided in the phone's time zone`() {
        val lateEvening = burstPhoto(1, at("2024-05-11T01:00:00Z")) // 22:00 on the 10th in Sao Paulo
        val groups = findSimilarGroups(listOf(lateEvening, burstPhoto(2, at("2024-05-11T01:00:05Z"))), emptyMap())

        val inUtc = groupsByDay(groups, ZoneOffset.UTC).single().months.single().days.single().date
        val inSaoPaulo = groupsByDay(groups, ZoneId.of("America/Sao_Paulo")).single().months.single().days.single().date

        assertEquals(LocalDate.of(2024, 5, 11), inUtc)
        assertEquals(LocalDate.of(2024, 5, 10), inSaoPaulo)
    }

    @Test
    fun `groups nest under year, month and day, newest first`() {
        val groups = findSimilarGroups(
            listOf(
                burstPhoto(1, at("2023-12-31T10:00:00Z")), burstPhoto(2, at("2023-12-31T10:00:03Z")),
                burstPhoto(3, at("2024-01-02T10:00:00Z")), burstPhoto(4, at("2024-01-02T10:00:03Z")),
                burstPhoto(5, at("2024-01-02T18:00:00Z")), burstPhoto(6, at("2024-01-02T18:00:03Z")),
            ),
            emptyMap(),
        )

        val years = groupsByDay(groups, ZoneOffset.UTC)

        assertEquals(listOf(2024, 2023), years.map { it.year })
        assertEquals(listOf(YearMonth.of(2024, 1)), years[0].months.map { it.month })
        val day = years[0].months.single().days.single()
        assertEquals(LocalDate.of(2024, 1, 2), day.date)
        assertEquals(listOf(5L, 3L), day.groups.map { it.key }) // the evening burst first
    }

    @Test
    fun `a group keeps its key when its first photo leaves it`() {
        val group = SimilarGroup(listOf(shot(1, 0), shot(2, 3), shot(3, 6)))

        val shrunk = SimilarGroup(group.items.drop(1), group.key)

        assertEquals(1L, shrunk.key)
        assertEquals(2L, SimilarGroup(group.items.drop(1)).key) // a new group is named after its first photo
    }
}
