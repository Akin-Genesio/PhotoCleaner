// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TopLevelTest {

    @Test
    fun `the bottom bar has the four places, in order, and each one is its own route`() {
        assertEquals(listOf("home", "gallery", "trash", "settings"), TopLevel.entries.map { it.route })
        assertEquals(4, topLevelRoutes.size)
    }

    @Test
    fun `the review, the lists and the viewer are not places of the bar, so they are full screen`() {
        for (route in listOf("review/all", "viewer/all/1", "months", "explore", "similar/camera", "non-photos", "faq", "about", "vault")) {
            assertFalse(route, route in topLevelRoutes)
        }
        assertTrue("home" in topLevelRoutes)
    }
}
