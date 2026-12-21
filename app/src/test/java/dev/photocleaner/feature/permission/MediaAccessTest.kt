// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.permission

import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Test

/** The access level for every combination of granted permissions, on each Android generation. */
class MediaAccessTest {

    private val android14 = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    private val android13 = Build.VERSION_CODES.TIRAMISU
    private val android12 = Build.VERSION_CODES.S

    private fun access(
        sdk: Int,
        images: Boolean = false,
        video: Boolean = false,
        selected: Boolean = false,
        legacy: Boolean = false,
    ) = computeMediaAccess(sdk, images, video, selected, legacy)

    @Test
    fun `android 14 with photos and videos is full access`() {
        assertEquals(MediaAccess.FULL, access(android14, images = true, video = true))
        assertEquals(MediaAccess.FULL, access(android14, images = true, video = true, selected = true))
    }

    @Test
    fun `android 14 with photos only is missing the videos`() {
        assertEquals(MediaAccess.NO_VIDEOS, access(android14, images = true))
        // This is exactly the state of a phone that had the app before videos were supported.
        assertEquals(MediaAccess.NO_VIDEOS, access(android14, images = true, selected = true))
    }

    @Test
    fun `android 14 with only the selection permission is partial access`() {
        assertEquals(MediaAccess.PARTIAL, access(android14, selected = true))
        assertEquals(MediaAccess.PARTIAL, access(android14, video = true, selected = true))
    }

    @Test
    fun `android 14 with videos but no photos counts as no access, since photos are the core`() {
        assertEquals(MediaAccess.DENIED, access(android14, video = true))
    }

    @Test
    fun `android 14 with nothing granted is denied`() {
        assertEquals(MediaAccess.DENIED, access(android14))
    }

    @Test
    fun `android 13 has no selection permission, so photos only means no videos`() {
        assertEquals(MediaAccess.FULL, access(android13, images = true, video = true))
        assertEquals(MediaAccess.NO_VIDEOS, access(android13, images = true))
        assertEquals(MediaAccess.DENIED, access(android13, video = true))
        assertEquals(MediaAccess.DENIED, access(android13))
        // The selection permission does not exist on 13: even if reported, it must not grant partial access.
        assertEquals(MediaAccess.DENIED, access(android13, selected = true))
    }

    @Test
    fun `android 12 and older use the single storage permission for everything`() {
        assertEquals(MediaAccess.FULL, access(android12, legacy = true))
        assertEquals(MediaAccess.DENIED, access(android12))
        assertEquals(MediaAccess.DENIED, access(android12, images = true, video = true)) // those permissions do not exist there
    }
}
