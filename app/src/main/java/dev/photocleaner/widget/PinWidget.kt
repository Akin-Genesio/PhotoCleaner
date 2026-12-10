package dev.photocleaner.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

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

    /** True when the launcher reported that the widget was added since [since] (milliseconds). */
    fun confirmedSince(since: Long): Boolean = confirmedAt >= since

    /** Xiaomi's "background autostart" list, where a widget's buttons need the app to be allowed; null on other phones. */
    fun autostartSettings(context: Context): Intent? {
        val intent = Intent().setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
        return intent.takeIf { it.resolveActivity(context.packageManager) != null }
    }

    /** The screen where the user can allow shortcuts and widgets on the home screen: Xiaomi's own, else the app's settings. */
    fun permissionSettings(context: Context): Intent {
        val xiaomi = Intent("miui.intent.action.APP_PERM_EDITOR")
            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
            .putExtra("extra_pkgname", context.packageName)
        if (xiaomi.resolveActivity(context.packageManager) != null) return xiaomi
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    }
}
