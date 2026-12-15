package dev.photocleaner.domain.reminder

import dev.photocleaner.domain.model.reminderCount
import dev.photocleaner.domain.model.shouldRemind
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
    fun `fifty new items or more are worth a reminder, fewer are not`() {
        assertFalse(shouldRemind(49))
        assertTrue(shouldRemind(50))
        assertTrue(shouldRemind(51))
    }

    @Test
    fun `the number shown is a whole number of steps, so 62 reads 50 and 130 reads 100`() {
        assertEquals(50, reminderCount(50))
        assertEquals(50, reminderCount(62))
        assertEquals(100, reminderCount(100))
        assertEquals(100, reminderCount(130))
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
