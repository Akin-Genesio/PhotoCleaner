package dev.photocleaner.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

private const val PLAY_STORE_PACKAGE = "com.android.vending"

/**
 * Opens the app's page in the Play Store app, to rate it; the web page when that app is missing. The store is named
 * on purpose: a bare `market://` link makes some phones (Xiaomi) offer their own store instead.
 */
fun openPlayStorePage(context: Context) {
    val id = context.packageName
    val store = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id"))
        .setPackage(PLAY_STORE_PACKAGE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(store)
    } catch (e: ActivityNotFoundException) {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
