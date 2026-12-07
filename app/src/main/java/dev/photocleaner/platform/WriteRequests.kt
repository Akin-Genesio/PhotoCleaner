package dev.photocleaner.platform

import android.app.Activity
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import dev.photocleaner.domain.write.MediaWrite
import dev.photocleaner.domain.write.WriteItem

/**
 * Shows the system's confirmation for [pending] whenever a new request is handed over, and reports
 * the answer. The Android side of [dev.photocleaner.domain.write.WriteCoordinator].
 *
 * Keyed on the request, so the next batch opens the next dialog; [inFlight] (kept outside the
 * screen) stops a second dialog when the screen is recreated while the first is open.
 *
 * @param isInFlight read when the effect runs, because it can change between the key and the launch.
 */
@Composable
fun WriteRequestEffect(
    write: MediaWrite,
    pending: List<WriteItem>?,
    isInFlight: () -> Boolean,
    onLaunched: () -> Unit,
    onFailed: () -> Unit,
    onResult: (allowed: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        onResult(result.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(pending) {
        if (pending != null && !isInFlight()) {
            try {
                val uris = pending.map { mediaUri(it.type, it.id) }
                val sender = when (write) {
                    MediaWrite.Delete -> MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender
                }
                onLaunched()
                launcher.launch(IntentSenderRequest.Builder(sender).build())
            } catch (e: Exception) {
                onFailed()
            }
        }
    }
}
