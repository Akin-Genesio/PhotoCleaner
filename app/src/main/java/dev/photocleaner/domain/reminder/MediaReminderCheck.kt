package dev.photocleaner.domain.reminder

import dev.photocleaner.domain.model.reminderCount
import dev.photocleaner.domain.model.shouldRemind
import dev.photocleaner.domain.repository.MediaSource
import dev.photocleaner.domain.repository.ReminderSettings

/**
 * The reminder to review new photos and videos. New means added to the phone after a baseline: the moment of the
 * last reminder, or of the last time the user opened the app, whichever is later. Nothing needs the whole gallery
 * loaded, only a count.
 *
 * @param now the clock in seconds, injected so a test does not wait.
 */
class MediaReminderCheck(
    private val source: MediaSource,
    private val settings: ReminderSettings,
    private val now: () -> Long = { System.currentTimeMillis() / 1000 },
) {

    /**
     * Counts what was added since the baseline. Returns the number to show ("50+", "100+" as 50, 100) when there are
     * enough new items and the reminder is on, and then starts counting again from now. The first run only sets the
     * baseline: the photos already on the phone are not news.
     */
    suspend fun check(): Int? {
        if (!settings.enabled) return null
        if (settings.baselineSeconds == 0L) {
            settings.baselineSeconds = now()
            return null
        }
        val added = source.countAddedSince(settings.baselineSeconds)
        if (!shouldRemind(added)) return null
        settings.baselineSeconds = now()
        return reminderCount(added)
    }

    /** The user is in the app: whatever was added so far is about to be seen, so counting starts again from now. */
    fun markSeen() {
        settings.baselineSeconds = now()
    }
}
