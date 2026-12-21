// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.platform

import android.content.Context
import android.content.Intent

/**
 * Xiaomi's own settings screens, which a widget leans on there: its launcher asks for "background autostart" before a
 * widget's buttons may wake the app, and for the home-screen shortcut permission before it adds a widget. Each is null
 * on a phone that does not have the screen.
 */
object XiaomiSettings {

    private const val SECURITY_CENTER = "com.miui.securitycenter"

    /** The list where an app is allowed to start in the background. */
    fun autostart(context: Context): Intent? =
        Intent().setClassName(SECURITY_CENTER, "com.miui.permcenter.autostart.AutoStartManagementActivity").ifResolvable(context)

    /** The permissions of this app, which include the home-screen shortcuts. */
    fun appPermissions(context: Context): Intent? =
        Intent("miui.intent.action.APP_PERM_EDITOR")
            .setClassName(SECURITY_CENTER, "com.miui.permcenter.permissions.PermissionsEditorActivity")
            .putExtra("extra_pkgname", context.packageName)
            .ifResolvable(context)

    private fun Intent.ifResolvable(context: Context): Intent? = takeIf { resolveActivity(context.packageManager) != null }
}
