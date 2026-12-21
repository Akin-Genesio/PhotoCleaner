// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.photocleaner.MainActivity
import dev.photocleaner.R
import dev.photocleaner.ui.common.Fmt

/** The notification that reminds the user to review new photos and videos. */
object ReminderNotification {
    private const val CHANNEL = "reminders"
    private const val ID = 1

    /** Whether Android lets the app show notifications: the permission on Android 13+, and the user's switch in settings. */
    fun allowed(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Shows "You added [count]+ media files..."; tapping it opens the app. Does nothing when notifications are not allowed. */
    fun show(context: Context, count: Int) {
        if (!allowed(context)) return
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = context.getString(R.string.reminder_text, Fmt.number(count))
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission") // allowed() checked it above
        manager.notify(ID, notification)
    }

    /** Takes the reminder off the screen, for when the user is already in the app. */
    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(ID)
}
