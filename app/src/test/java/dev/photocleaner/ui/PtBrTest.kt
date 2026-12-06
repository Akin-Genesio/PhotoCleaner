package dev.photocleaner.ui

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
    fun `month and year are in Portuguese with a capital letter`() {
        assertEquals("Dezembro de 2026", PtBr.monthYear(YearMonth.of(2026, 12)))
        assertEquals("Março de 2025", PtBr.monthYear(YearMonth.of(2025, 3)))
    }

    @Test
    fun `month name alone, for lists under a year heading`() {
        assertEquals("Março", PtBr.monthName(YearMonth.of(2025, 3)))
        assertEquals("Janeiro", PtBr.monthName(YearMonth.of(2024, 1)))
    }
}
