package dev.photocleaner.platform

import android.content.Context

/**
 * Whether the app has already shown the system's permission dialog. Android reports "cannot ask again" the same way
 * before the first request and after the last allowed denial, so only this memory tells the two apart.
 */
object PermissionHistory {
    private const val FILE = "permission_prefs"
    private const val KEY_ASKED = "media_asked"

    fun asked(context: Context): Boolean = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_ASKED, false)

    fun markAsked(context: Context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_ASKED, true).apply()
    }
}
