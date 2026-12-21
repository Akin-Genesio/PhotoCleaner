// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

private const val PLAY_STORE_PACKAGE = "com.android.vending"

/** Starts [intent] from anywhere; false when nothing on the phone can handle it, so no caller has to catch the exception. */
private fun Context.tryStart(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (e: ActivityNotFoundException) {
    false
}

/** Opens a web page in the browser; does nothing on a phone that has none. */
fun openUrl(context: Context, url: String) {
    context.tryStart(Intent(Intent.ACTION_VIEW, url.toUri()))
}

/**
 * Opens the app's page in the Play Store app, to rate it; the web page when that app is missing. The store is named
 * on purpose: a bare `market://` link makes some phones (Xiaomi) offer their own store instead.
 */
fun openPlayStorePage(context: Context) {
    val id = context.packageName
    val store = Intent(Intent.ACTION_VIEW, "market://details?id=$id".toUri()).setPackage(PLAY_STORE_PACKAGE)
    if (!context.tryStart(store)) openUrl(context, "https://play.google.com/store/apps/details?id=$id")
}
