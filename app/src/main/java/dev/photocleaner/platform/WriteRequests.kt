// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.platform

import android.app.Activity
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.photocleaner.domain.write.MediaWrite
import dev.photocleaner.domain.write.WriteCoordinator
import kotlinx.coroutines.launch

/**
 * Shows the system's confirmation for each request the [coordinator] hands out, and reports the
 * answer. The Android side of [WriteCoordinator]; it asks the coordinator itself for the next
 * request, so a screen only wires the two outcomes.
 *
 * @param onFailed the system request could not be built or shown.
 * @param onResult the user answered the dialog; the caller records what really changed.
 */
@Composable
fun WriteRequestEffect(coordinator: WriteCoordinator) {
    val scope = rememberCoroutineScope()
    WriteRequestEffect(coordinator, onFailed = coordinator::reset, onResult = { allowed -> scope.launch { coordinator.resolve(allowed) } })
}

/** As above, for a caller that reads how each write ended (the trash tells the user). */
@Composable
fun WriteRequestEffect(
    coordinator: WriteCoordinator,
    onFailed: () -> Unit,
    onResult: (allowed: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        onResult(result.resultCode == Activity.RESULT_OK)
    }
    val progress by coordinator.progress.collectAsStateWithLifecycle()
    // Keyed on the request, so the next batch opens the next dialog.
    LaunchedEffect(progress.current) {
        val batch = coordinator.takeRequest() ?: return@LaunchedEffect
        try {
            val uris = batch.map { mediaUri(it.type, it.id) }
            val sender = when (val write = coordinator.progress.value.write ?: return@LaunchedEffect) {
                MediaWrite.Delete -> MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender
                is MediaWrite.Favorite -> MediaStore.createFavoriteRequest(context.contentResolver, uris, write.value).intentSender
            }
            launcher.launch(IntentSenderRequest.Builder(sender).build())
        } catch (e: Exception) {
            onFailed()
        }
    }
}
