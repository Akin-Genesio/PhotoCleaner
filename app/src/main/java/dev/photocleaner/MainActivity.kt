package dev.photocleaner

import android.os.Bundle
import androidx.activity.ComponentActivity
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
import dev.photocleaner.feature.permission.PermissionScreen
import dev.photocleaner.feature.permission.currentMediaAccess
import dev.photocleaner.feature.permission.isLimited
import dev.photocleaner.navigation.AppNavHost
import dev.photocleaner.ui.theme.PhotoCleanerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PhotoCleanerTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppRoot()
                }
            }
        }
    }
}

@Composable
private fun AppRoot() {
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
        AppNavHost(access)
    } else {
        PermissionScreen(
            access = access,
            onAccessChanged = { access = currentMediaAccess(context) },
            onContinuePartial = { limitedAccepted = true },
        )
    }
}
