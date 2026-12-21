// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.write

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionStateTest {

    private val selection = SelectionState()

    @Test
    fun `starts empty`() {
        assertTrue(selection.selected.value.isEmpty())
    }

    @Test
    fun `toggling twice leaves it as it was`() {
        selection.toggle(4)
        assertEquals(setOf(4L), selection.selected.value)
        selection.toggle(4)
        assertTrue(selection.selected.value.isEmpty())
    }

    @Test
    fun `select all replaces what was picked, clear empties it`() {
        selection.toggle(9)
        selection.selectAll(listOf(1, 2, 3))
        assertEquals(setOf(1L, 2L, 3L), selection.selected.value)
        selection.clear()
        assertTrue(selection.selected.value.isEmpty())
    }

    @Test
    fun `ids that left the screen are dropped when read through within`() {
        selection.selectAll(listOf(1, 2, 3))

        assertEquals(setOf(1L, 3L), SelectionState.within(selection.selected.value, present = setOf(1L, 3L, 8L)))
    }
}
