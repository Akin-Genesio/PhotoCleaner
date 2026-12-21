// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.reminder

import dev.photocleaner.testing.FakeMediaSource
import dev.photocleaner.testing.FakeReminderSettings
import dev.photocleaner.testing.photos
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaReminderCheckTest {

    private var now = 1_000L
    private val source = FakeMediaSource()
    private val settings = FakeReminderSettings(baselineSeconds = 1_000L)
    private val reminder = MediaReminderCheck(source, settings, now = { now })

    /** [count] photos, all added at [at] seconds. */
    private fun addPhotos(count: Int, at: Long) {
        val first = source.items.size + 1L
        val added = photos(*LongArray(count) { first + it })
        source.items = source.items + added
        added.forEach { source.addedAtSeconds[it.id] = at }
    }

    @Test
    fun `the number shown is a whole number of fifties, so 62 reads 50 and 130 reads 100`() = runBlocking {
        for ((added, shown) in listOf(50 to 50, 51 to 50, 62 to 50, 100 to 100, 130 to 100)) {
            val fresh = FakeMediaSource()
            val check = MediaReminderCheck(fresh, FakeReminderSettings(baselineSeconds = 1_000L), now = { 2_000L })
            val items = photos(*LongArray(added) { it + 1L })
            fresh.items = items
            items.forEach { fresh.addedAtSeconds[it.id] = 1_500L }

            assertEquals("$added new", shown, check.check())
        }
    }

    @Test
    fun `the first run only sets the baseline, the photos already there are not news`() = runBlocking {
        val first = FakeReminderSettings(baselineSeconds = 0L)
        addPhotos(200, at = 500)

        assertNull(MediaReminderCheck(source, first, now = { 2_000L }).check())

        assertEquals(2_000L, first.baselineSeconds)
    }

    @Test
    fun `fewer than fifty new items give no reminder and keep counting from the same baseline`() = runBlocking {
        addPhotos(49, at = 1_500)

        assertNull(reminder.check())

        assertEquals(1_000L, settings.baselineSeconds)
    }

    @Test
    fun `fifty new items give a reminder and the count starts again from now`() = runBlocking {
        addPhotos(62, at = 1_500)
        now = 2_000

        assertEquals(50, reminder.check())

        assertEquals(2_000L, settings.baselineSeconds)
        assertNull(reminder.check()) // the same items do not remind twice
    }

    @Test
    fun `old items do not count, only the ones added after the baseline`() = runBlocking {
        addPhotos(200, at = 900)
        addPhotos(10, at = 1_100)

        assertNull(reminder.check())
    }

    @Test
    fun `after a reminder another fifty remind again`() = runBlocking {
        addPhotos(50, at = 1_500)
        now = 2_000
        assertEquals(50, reminder.check())

        addPhotos(120, at = 2_500)
        now = 3_000

        assertEquals(100, reminder.check())
    }

    @Test
    fun `opening the app starts the count from now, so what came before does not remind`() = runBlocking {
        addPhotos(80, at = 1_500)
        now = 2_000

        reminder.markSeen()

        assertNull(reminder.check())
        assertEquals(2_000L, settings.baselineSeconds)
    }

    @Test
    fun `a reminder that is off says nothing and does not touch the baseline`() = runBlocking {
        settings.enabled = false
        addPhotos(80, at = 1_500)

        assertNull(reminder.check())

        assertEquals(1_000L, settings.baselineSeconds)
    }
}
