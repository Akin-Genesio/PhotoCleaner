// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

class FmtTest {

    private val pt = Locale.forLanguageTag("pt-BR")
    private val en = Locale.forLanguageTag("en-US")

    @Test
    fun `numbers follow the thousands separator of the language`() {
        assertEquals("11.451", Fmt.number(11451, pt))
        assertEquals("11,451", Fmt.number(11451, en))
        assertEquals("999", Fmt.number(999, pt))
        assertEquals("0", Fmt.number(0, en))
    }

    @Test
    fun `sizes use units of 1000 like Android, with the decimal mark of the language`() {
        assertEquals("0 B", Fmt.size(0, pt))
        assertEquals("999 B", Fmt.size(999, pt))
        assertEquals("1 kB", Fmt.size(1_000, pt))
        assertEquals("1,5 MB", Fmt.size(1_500_000, pt))
        assertEquals("1.5 MB", Fmt.size(1_500_000, en))
        assertEquals("45,3 MB", Fmt.size(45_300_000, pt))
        assertEquals("123 MB", Fmt.size(123_400_000, pt))
        assertEquals("1,2 GB", Fmt.size(1_234_000_000, pt))
    }

    @Test
    fun `month and year are in the language of the phone, with a capital letter`() {
        assertEquals("Dezembro de 2026", Fmt.monthYear(YearMonth.of(2026, 12), pt))
        assertEquals("Março de 2025", Fmt.monthYear(YearMonth.of(2025, 3), pt))
        assertEquals("December 2026", Fmt.monthYear(YearMonth.of(2026, 12), en))
        assertEquals("March 2025", Fmt.monthYear(YearMonth.of(2025, 3), en))
    }

    @Test
    fun `month name alone, for lists under a year heading`() {
        assertEquals("Março", Fmt.monthName(YearMonth.of(2025, 3), pt))
        assertEquals("Janeiro", Fmt.monthName(YearMonth.of(2024, 1), pt))
        assertEquals("March", Fmt.monthName(YearMonth.of(2025, 3), en))
    }

    @Test
    fun `a day reads naturally in each language`() {
        assertEquals("8 de dezembro · terça-feira", Fmt.day(LocalDate.of(2026, 12, 8), pt))
        assertEquals("December 8 · Tuesday", Fmt.day(LocalDate.of(2026, 12, 8), en))
    }

    @Test
    fun `durations are shown as minutes and seconds, with hours only when needed`() {
        assertEquals("0:00", Fmt.duration(0))
        assertEquals("0:07", Fmt.duration(7_000))
        assertEquals("1:05", Fmt.duration(65_000))
        assertEquals("12:34", Fmt.duration(754_000))
        assertEquals("1:02:03", Fmt.duration(3_723_000))
    }

    @Test
    fun `durations round down to the second`() {
        assertEquals("0:00", Fmt.duration(999))
        assertEquals("0:07", Fmt.duration(7_999))
        assertEquals("0:00", Fmt.duration(-5))
    }

    @Test
    fun `the app speaks Portuguese for any Portuguese phone, the phone's English, and English for any other language`() {
        assertEquals("pt", Fmt.appLocale(Locale.forLanguageTag("pt-PT")).language)
        assertEquals("pt-BR", Fmt.appLocale(Locale.forLanguageTag("pt-BR")).toLanguageTag())
        assertEquals("en-GB", Fmt.appLocale(Locale.forLanguageTag("en-GB")).toLanguageTag())
        assertEquals(Locale.ENGLISH, Fmt.appLocale(Locale.forLanguageTag("es-ES")))
        assertEquals(Locale.ENGLISH, Fmt.appLocale(Locale.forLanguageTag("ja-JP")))
    }

    @Test
    fun `a single date is written out with its year in the language`() {
        val date = LocalDate.of(2026, 12, 19)

        assertEquals("Sat, Dec 19, 2026", Fmt.shortDate(date, en))
        assertEquals("sáb., 19 de dez. de 2026", Fmt.shortDate(date, pt).lowercase())
    }
}
