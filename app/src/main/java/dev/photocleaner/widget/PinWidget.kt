// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import dev.photocleaner.platform.XiaomiSettings
import kotlinx.coroutines.delay

/** Whether the launcher confirmed the last request to add the widget (it reports back only when the user adds it). */
class PinResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        PinWidget.confirmedAt = System.currentTimeMillis()
    }
}

/** Asking the launcher to put the widget on the home screen, and the way out when it silently refuses. */
object PinWidget {

    @Volatile
    internal var confirmedAt: Long = 0

    /** False when the launcher cannot take such requests at all. Even true does not mean it will show the dialog. */
    fun request(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false
        val callback = PendingIntent.getBroadcast(
            context, 0, Intent(context, PinResultReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        return manager.requestPinAppWidget(ComponentName(context, PhotoOfTheDayReceiver::class.java), null, callback)
    }

    /**
     * Asks the launcher for the widget and says what came of it. Some launchers put the widget on the home screen at
     * once and only report it back, so the report is awaited for a couple of seconds. [appWasCovered] says whether the
     * app was paused meanwhile, which is what the launcher's own confirmation window does.
     */
    suspend fun requestAndAwait(context: Context, appWasCovered: () -> Boolean): PinOutcome {
        val since = System.currentTimeMillis()
        if (!request(context)) return PinOutcome.Refused
        repeat(CONFIRMATION_POLLS) {
            if (confirmedAt >= since) return PinOutcome.Added
            delay(POLL_MILLIS)
        }
        return when {
            confirmedAt >= since -> PinOutcome.Added
            appWasCovered() -> PinOutcome.Prompted
            else -> PinOutcome.Refused
        }
    }

    /** The screen where the user can allow shortcuts and widgets on the home screen: Xiaomi's own, else the app's settings. */
    fun permissionSettings(context: Context): Intent =
        XiaomiSettings.appPermissions(context)
            ?: Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

    private const val CONFIRMATION_POLLS = 20
    private const val POLL_MILLIS = 100L
}

/** How a request to add the widget ended: reported added, left to the user in the launcher's window, or turned down. */
enum class PinOutcome { Added, Prompted, Refused }
