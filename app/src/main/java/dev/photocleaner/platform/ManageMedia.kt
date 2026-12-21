// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.platform

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings

/** The special access exists from Android 12; on Android 11 the system always asks. */
val manageMediaAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * Whether the user granted the app the media-management access. With it, favouriting, moving and the like go
 * through without the system's confirmation dialog.
 */
fun canManageMedia(context: Context): Boolean =
    manageMediaAvailable && MediaStore.canManageMedia(context)

/** The system screen where the user grants (or takes back) the access for this app. */
fun manageMediaSettingsIntent(context: Context): Intent? =
    if (manageMediaAvailable) {
        Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA, Uri.parse("package:${context.packageName}"))
    } else {
        null
    }
