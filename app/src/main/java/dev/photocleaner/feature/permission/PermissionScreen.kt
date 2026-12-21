// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.permission

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import dev.photocleaner.R
import dev.photocleaner.domain.repository.MediaAccessSettings

/**
 * Explains why the gallery is needed and asks for it.
 *
 * @param access the current access level; [MediaAccess.FULL] is never shown here.
 * @param onAccessChanged called after the system dialog closes so the caller re-reads the access level.
 * @param onContinuePartial the user accepted reviewing only the photos they selected.
 */
@Composable
fun PermissionScreen(
    access: MediaAccess,
    onAccessChanged: () -> Unit,
    onContinuePartial: () -> Unit,
    settings: MediaAccessSettings,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current

    // Android stops showing the dialog after repeated denials; from then on only Settings can grant access.
    var blocked by rememberSaveable {
        val canAskAgain = activity?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, mediaPermissions().first()) } ?: true
        mutableStateOf(startsBlocked(access, settings.permissionAsked, canAskAgain))
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        settings.permissionAsked = true
        onAccessChanged()
        val stillDenied = currentMediaAccess(context) == MediaAccess.DENIED
        val canAskAgain = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, mediaPermissions().first())
        } ?: true
        blocked = stillDenied && !canAskAgain
    }

    val partial = access == MediaAccess.PARTIAL
    val noVideos = access == MediaAccess.NO_VIDEOS
    val limited = access.isLimited

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(
                when {
                    partial -> R.string.partial_title
                    noVideos -> R.string.videos_title
                    else -> R.string.permission_title
                },
            ),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(
                when {
                    partial -> R.string.partial_body
                    noVideos -> R.string.videos_body
                    blocked -> R.string.permission_blocked_body
                    else -> R.string.permission_body
                },
            ),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))

        if (blocked && !limited) {
            Button(onClick = { openAppSettings(context) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.permission_button_settings))
            }
        } else {
            Button(
                onClick = { launcher.launch(mediaPermissions()) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(
                        when {
                            partial -> R.string.partial_button_all
                            noVideos -> R.string.videos_button_allow
                            else -> R.string.permission_button_allow
                        },
                    ),
                )
            }
        }

        if (limited) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onContinuePartial, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (noVideos) R.string.videos_button_continue else R.string.partial_button_continue))
            }
            TextButton(onClick = { openAppSettings(context) }) {
                Text(stringResource(R.string.permission_button_settings))
            }
        }
    }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    )
    context.startActivity(intent)
}
