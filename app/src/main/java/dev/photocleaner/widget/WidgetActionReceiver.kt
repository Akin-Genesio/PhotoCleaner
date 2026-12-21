// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import dev.photocleaner.PhotoCleanerApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * What the widget's two buttons send. A receiver of the app's own runs the work, instead of the launcher's callback
 * route, so a tap still does its job when the app's process was stopped: the system starts it for this broadcast and
 * keeps it alive while [goAsync] is open.
 */
class WidgetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext
        val photos = (app as PhotoCleanerApp).container.widgetPhotos
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                when (action) {
                    REFRESH -> photos.refresh(force = true)
                    TRASH -> photos.trashCurrent()
                }
                PhotoOfTheDayWidget().updateAll(app)
            } catch (e: Exception) {
                android.util.Log.w("PhotoOfTheDay", "widget action $action failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val REFRESH = "dev.photocleaner.widget.REFRESH"
        const val TRASH = "dev.photocleaner.widget.TRASH"

        fun intent(context: Context, action: String): Intent =
            Intent(context, WidgetActionReceiver::class.java).setAction(action)
    }
}
