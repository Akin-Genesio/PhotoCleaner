package dev.photocleaner.domain.model

/** The reminder fires for every this-many photos and videos added to the phone. */
const val REMINDER_STEP = 50

/** Whether [newCount] added items are enough to remind. */
fun shouldRemind(newCount: Int): Boolean = newCount >= REMINDER_STEP

/** The count the notification shows: [newCount] down to a whole number of steps, so 62 reads "50+" and 130 reads "100+". */
fun reminderCount(newCount: Int): Int = newCount / REMINDER_STEP * REMINDER_STEP
