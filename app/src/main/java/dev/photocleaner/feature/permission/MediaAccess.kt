// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.permission

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

enum class MediaAccess {
    /** Every photo and video on the device is readable. */
    FULL,

    /** Android 13+: photos are readable but videos are not (yet). */
    NO_VIDEOS,

    /** Android 14+ "Select photos": only the items the user picked are readable. */
    PARTIAL,

    DENIED,
}

/** Works, but with less than it could: the user may carry on anyway or grant the rest. */
val MediaAccess.isLimited: Boolean get() = this == MediaAccess.PARTIAL || this == MediaAccess.NO_VIDEOS

/**
 * The access level for a set of granted permissions. Pure, so every combination can be tested:
 *
 * - Android 14+ (API 34): photos and videos are separate permissions; "selected items" is a third.
 *   Photos alone means videos are missing; the selection permission alone is partial access.
 * - Android 13 (API 33): photos and videos are separate permissions.
 * - Android 12 and older: one storage permission covers both.
 *
 * Photos are the core of the app, so having only the video permission counts as no access.
 */
fun computeMediaAccess(sdk: Int, images: Boolean, video: Boolean, userSelected: Boolean, legacyStorage: Boolean): MediaAccess =
    when {
        sdk >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> when {
            images && video -> MediaAccess.FULL
            images -> MediaAccess.NO_VIDEOS
            userSelected -> MediaAccess.PARTIAL
            else -> MediaAccess.DENIED
        }
        sdk >= Build.VERSION_CODES.TIRAMISU -> when {
            images && video -> MediaAccess.FULL
            images -> MediaAccess.NO_VIDEOS
            else -> MediaAccess.DENIED
        }
        else -> if (legacyStorage) MediaAccess.FULL else MediaAccess.DENIED
    }

/** Permissions to request together; the set depends on the Android version. */
fun mediaPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    )
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
    )
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

fun currentMediaAccess(context: Context): MediaAccess {
    fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    return computeMediaAccess(
        sdk = Build.VERSION.SDK_INT,
        images = granted(Manifest.permission.READ_MEDIA_IMAGES),
        video = granted(Manifest.permission.READ_MEDIA_VIDEO),
        userSelected = granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED),
        legacyStorage = granted(Manifest.permission.READ_EXTERNAL_STORAGE),
    )
}

/**
 * Whether the permission screen should open straight on "Open settings": access is denied, the system dialog was shown
 * before ([askedBefore]) and Android will not show it again ([canAskAgain] false). Without this, the first tap would
 * do nothing visible and only then turn into the settings button.
 */
fun startsBlocked(access: MediaAccess, askedBefore: Boolean, canAskAgain: Boolean): Boolean =
    access == MediaAccess.DENIED && askedBefore && !canAskAgain
