package dev.photocleaner.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class TrashShortcutTest {

    @Test
    fun `the badge writes the count up to 99 and 99+ from 100 on`() {
        assertEquals("1", trashBadgeText(1))
        assertEquals("42", trashBadgeText(42))
        assertEquals("99", trashBadgeText(99))
        assertEquals("99+", trashBadgeText(100))
        assertEquals("99+", trashBadgeText(12_345))
    }
}
