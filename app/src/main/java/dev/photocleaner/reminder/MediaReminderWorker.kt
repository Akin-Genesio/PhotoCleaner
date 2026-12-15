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

    /** Every 6 hours; keeps the existing schedule when there already is one. */
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<MediaReminderWorker>(6, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(NAME)
    }
}
