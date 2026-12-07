package dev.photocleaner.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.YearMonth

class PtBrTest {

    @Test
    fun `numbers use the Brazilian thousands separator`() {
        assertEquals("11.451", PtBr.number(11451))
        assertEquals("999", PtBr.number(999))
        assertEquals("0", PtBr.number(0))
    }

    @Test
    fun `sizes use units of 1000 like Android, with a decimal comma`() {
        assertEquals("0 B", PtBr.size(0))
        assertEquals("999 B", PtBr.size(999))
        assertEquals("1 kB", PtBr.size(1_000))
        assertEquals("1,5 MB", PtBr.size(1_500_000))
        assertEquals("45,3 MB", PtBr.size(45_300_000))
        assertEquals("123 MB", PtBr.size(123_400_000))
        assertEquals("1,2 GB", PtBr.size(1_234_000_000))
    }

    @Test
    fun `month and year are in Portuguese with a capital letter`() {
        assertEquals("Dezembro de 2026", PtBr.monthYear(YearMonth.of(2026, 12)))
        assertEquals("Março de 2025", PtBr.monthYear(YearMonth.of(2025, 3)))
    }

    @Test
    fun `month name alone, for lists under a year heading`() {
        assertEquals("Março", PtBr.monthName(YearMonth.of(2025, 3)))
        assertEquals("Janeiro", PtBr.monthName(YearMonth.of(2024, 1)))
    }

    @Test
    fun `durations are shown as minutes and seconds, with hours only when needed`() {
        assertEquals("0:00", PtBr.duration(0))
        assertEquals("0:07", PtBr.duration(7_000))
        assertEquals("1:05", PtBr.duration(65_000))
        assertEquals("12:34", PtBr.duration(754_000))
        assertEquals("1:02:03", PtBr.duration(3_723_000))
    }

    @Test
    fun `durations round down to the second`() {
        assertEquals("0:00", PtBr.duration(999))
        assertEquals("0:07", PtBr.duration(7_999))
        assertEquals("0:00", PtBr.duration(-5))
    }
}
