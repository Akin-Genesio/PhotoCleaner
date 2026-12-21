// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.photocleaner.PhotoCleanerApp
import java.util.concurrent.TimeUnit

/** Every few hours: counts what was added to the phone and, when there is enough, shows the reminder. */
class MediaReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // Without permission nothing can be shown, so do not use up the new items on a reminder nobody sees.
        if (!ReminderNotification.allowed(applicationContext)) return Result.success()
        val count = (applicationContext as PhotoCleanerApp).container.mediaReminder.check()
        if (count != null) ReminderNotification.show(applicationContext, count)
        return Result.success()
    }
}

object MediaReminderWork {
    private const val NAME = "media-reminder"

    /** The periodic work exists if, and only if, the reminder is on; safe to call every time. */
    fun sync(context: Context, enabled: Boolean) {
        if (enabled) schedule(context) else cancel(context)
    }

    /** The app was opened: what arrived so far is about to be seen, so the count starts again and the reminder leaves the tray. */
    fun onAppOpened(app: PhotoCleanerApp) {
        app.container.mediaReminder.markSeen()
        ReminderNotification.cancel(app)
    }

    /** Every 6 hours; keeps the existing schedule when there already is one. */
    private fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<MediaReminderWorker>(6, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    private fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(NAME)
    }
}
