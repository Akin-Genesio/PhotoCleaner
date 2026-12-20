package dev.photocleaner.feature.about

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import dev.photocleaner.R
import dev.photocleaner.ui.common.BackTitleRow

/** Where the code is; the repository is private for now and opens to pull requests later. */
const val GITHUB_URL = "https://github.com/Akin-Genesio/PhotoCleaner"

/** Who made the app and why, that it stays free, how to suggest things, and where the code is. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        BackTitleRow(title = stringResource(R.string.about_title), onBack = onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            Paragraph(R.string.about_story)
            Paragraph(R.string.about_free)
            Paragraph(R.string.about_feedback)
            Paragraph(R.string.about_code)
            Button(onClick = {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, GITHUB_URL.toUri()))
                } catch (e: ActivityNotFoundException) {
                    // A phone without a browser has nothing to open the link with.
                }
            }) { Text(stringResource(R.string.about_github)) }
            if (version.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                Text(
                    text = stringResource(R.string.about_version, version),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Paragraph(text: Int) {
    Text(text = stringResource(text), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(bottom = 16.dp))
}
