// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class FileNameDatesTest {

    private val zone = ZoneId.of("America/Sao_Paulo")
    private val now = LocalDate.of(2026, 12, 11).atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()

    private fun noon(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()

    private fun date(name: String?) = dateFromFileName(name, zone, now)

    @Test
    fun `WhatsApp photos and videos carry their day`() {
        assertEquals(noon(2020, 8, 22), date("IMG-20200822-WA0002.jpg"))
        assertEquals(noon(2026, 12, 6), date("VID-20261206-WA0000.mp4"))
    }

    @Test
    fun `camera and screenshot names carry their day`() {
        assertEquals(noon(2026, 12, 9), date("IMG_20261209_082536.jpg"))
        assertEquals(noon(2024, 1, 5), date("PXL_20240105_101500123.jpg"))
        assertEquals(noon(2023, 7, 14), date("Screenshot_20230714-101500.png"))
    }

    @Test
    fun `a date written with separators counts too`() {
        assertEquals(noon(2025, 3, 9), date("WhatsApp Image 2025-03-09 at 10.15.00.jpeg"))
        assertEquals(noon(2025, 3, 9), date("Photo 2025.03.09.png"))
    }

    @Test
    fun `a name with no date, or a number that only looks like one, has none`() {
        assertNull(date(null))
        assertNull(date("beach.jpg"))
        assertNull(date("1618512345678.jpg")) // a timestamp, the digits run on
        assertNull(date("IMG-20260231-WA0001.jpg")) // 31 February
        assertNull(date("IMG-19990101-WA0001.jpg")) // before 2000
        assertNull(date("IMG-20300101-WA0001.jpg")) // in the future
    }

    @Test
    fun `a day just ahead of now is allowed, for a phone with another time zone`() {
        assertEquals(noon(2026, 12, 12), date("IMG-20261212-WA0001.jpg"))
    }

    @Test
    fun `the first believable date wins when a name has several`() {
        assertEquals(noon(2024, 2, 2), date("IMG-20240202-WA0001 copy 20230101.jpg"))
    }

    @Test
    fun `an item takes its capture date before anything else`() {
        val taken = noon(2021, 5, 5)
        assertEquals(taken, itemDateMillis(taken, "IMG-20200822-WA0002.jpg", addedSeconds = 1_796_000_000, zone, now))
    }

    @Test
    fun `without a capture date the date in the name comes before the date it was added`() {
        assertEquals(noon(2020, 8, 22), itemDateMillis(0, "IMG-20200822-WA0002.jpg", addedSeconds = 1_796_000_000, zone, now))
    }

    @Test
    fun `with neither, the moment it was added stands for it`() {
        assertEquals(1_796_000_000_000L, itemDateMillis(0, "beach.jpg", addedSeconds = 1_796_000_000, zone, now))
        assertEquals(1_796_000_000_000L, itemDateMillis(0, null, addedSeconds = 1_796_000_000, zone, now))
    }
}
