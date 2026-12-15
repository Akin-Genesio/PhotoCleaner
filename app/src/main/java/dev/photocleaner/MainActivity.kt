package dev.photocleaner

import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.photocleaner.feature.permission.MediaAccess
import dev.photocleaner.reminder.MediaReminderWork
import dev.photocleaner.reminder.ReminderNotification
import dev.photocleaner.feature.permission.PermissionScreen
import dev.photocleaner.feature.permission.currentMediaAccess
import dev.photocleaner.feature.permission.isLimited
import dev.photocleaner.navigation.AppNavHost
import dev.photocleaner.ui.theme.PhotoCleanerTheme

class MainActivity : FragmentActivity() {

    /** A photo the widget asked to see, until the app has opened it. */
    private var photoToOpen by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // The reminder is on from the start; WorkManager keeps the schedule through updates and reboots, so asking again is harmless.
        val container = (application as PhotoCleanerApp).container
        if (container.reminderSettings.enabled) MediaReminderWork.schedule(this)
        // The vault closes once the app has been out of sight for a while (see VaultLock).
        val vaultLock = (application as PhotoCleanerApp).container.vaultLock
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) = vaultLock.onLeft()
            override fun onStart(owner: LifecycleOwner) {
                vaultLock.onReturned()
                // In the app: what was added so far is about to be seen, so the reminder counts from now.
                (application as PhotoCleanerApp).container.mediaReminder.markSeen()
                ReminderNotification.cancel(this@MainActivity)
            }
        })
        if (savedInstanceState == null) photoToOpen = photoIn(intent)
        setContent {
            PhotoCleanerTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppRoot(photoToOpen, onPhotoOpened = { photoToOpen = null })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        photoIn(intent)?.let { photoToOpen = it }
    }

    private fun photoIn(intent: Intent): Long? = intent.getLongExtra(EXTRA_OPEN_PHOTO, -1L).takeIf { it >= 0 }

    companion object {
        /** The id of a photo to open in the viewer, sent by the widget. */
        const val EXTRA_OPEN_PHOTO = "dev.photocleaner.OPEN_PHOTO"
    }
}

@Composable
private fun AppRoot(photoToOpen: Long?, onPhotoOpened: () -> Unit) {
    val context = LocalContext.current
    var access by remember { mutableStateOf(currentMediaAccess(context)) }
    // "Carry on anyway" for partial access, or for photos without videos. Not remembered across launches.
    var limitedAccepted by rememberSaveable { mutableStateOf(false) }

    // Re-read on every resume: the user may have changed the permission in system Settings.
    LifecycleResumeEffect(Unit) {
        access = currentMediaAccess(context)
        onPauseOrDispose { }
    }

    val limited = access.isLimited
    if (access == MediaAccess.FULL || (limited && limitedAccepted)) {
        AppNavHost(access, photoToOpen = photoToOpen, onPhotoOpened = onPhotoOpened)
    } else {
        PermissionScreen(
            access = access,
            onAccessChanged = { access = currentMediaAccess(context) },
            onContinuePartial = { limitedAccepted = true },
            settings = (context.applicationContext as PhotoCleanerApp).container.mediaAccessSettings,
        )
    }
}
