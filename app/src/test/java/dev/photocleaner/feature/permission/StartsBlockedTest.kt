// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.permission

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartsBlockedTest {

    @Test
    fun `after the last allowed denial the screen opens on the settings button`() {
        assertTrue(startsBlocked(MediaAccess.DENIED, askedBefore = true, canAskAgain = false))
    }

    @Test
    fun `before the first request Android also says it cannot ask again, which does not count`() {
        assertFalse(startsBlocked(MediaAccess.DENIED, askedBefore = false, canAskAgain = false))
    }

    @Test
    fun `while Android still shows the dialog the button asks for the permission`() {
        assertFalse(startsBlocked(MediaAccess.DENIED, askedBefore = true, canAskAgain = true))
    }

    @Test
    fun `only a denied access can be blocked`() {
        assertFalse(startsBlocked(MediaAccess.PARTIAL, askedBefore = true, canAskAgain = false))
        assertFalse(startsBlocked(MediaAccess.FULL, askedBefore = true, canAskAgain = false))
    }
}
