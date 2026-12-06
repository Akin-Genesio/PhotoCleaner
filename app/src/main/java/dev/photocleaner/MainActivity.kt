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
import dev.photocleaner.ui.permission.MediaAccess
import dev.photocleaner.ui.permission.PermissionScreen
import dev.photocleaner.ui.permission.currentMediaAccess
import dev.photocleaner.ui.navigation.AppNavHost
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
    var partialAccepted by rememberSaveable { mutableStateOf(false) }

    // Re-read on every resume: the user may have changed the permission in system Settings.
    LifecycleResumeEffect(Unit) {
        access = currentMediaAccess(context)
        onPauseOrDispose { }
    }

    if (access == MediaAccess.FULL || (access == MediaAccess.PARTIAL && partialAccepted)) {
        AppNavHost(access)
    } else {
        PermissionScreen(
            access = access,
            onAccessChanged = { access = currentMediaAccess(context) },
            onContinuePartial = { partialAccepted = true },
        )
    }
}
