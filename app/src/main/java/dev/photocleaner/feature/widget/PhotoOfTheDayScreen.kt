package dev.photocleaner.feature.widget

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlinx.coroutines.delay
import dev.photocleaner.widget.PinWidget
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.photocleaner.R
import dev.photocleaner.domain.model.WIDGET_CATEGORIES
import dev.photocleaner.platform.uri
import dev.photocleaner.widget.PhotoOfTheDayWidget
import dev.photocleaner.ui.common.BackTitleRow
import dev.photocleaner.ui.common.LoadingState
import dev.photocleaner.ui.common.PtBr
import dev.photocleaner.ui.common.label

/** Chooses where the widget's photos come from, shows today's photo, and puts the widget on the home screen. */
@Composable
fun PhotoOfTheDayScreen(onBack: () -> Unit, viewModel: PhotoOfTheDayViewModel) {
    LaunchedEffect(viewModel) { viewModel.load() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var requests by remember { mutableIntStateOf(0) }
    var requestedAt by remember { mutableLongStateOf(0L) }
    var leftTheApp by remember { mutableStateOf(false) }
    var showPinHelp by remember { mutableStateOf(false) }
    // The launcher's confirmation covers this screen (the app pauses); when nothing does, the launcher turned the request down.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { leftTheApp = true }
    LaunchedEffect(requests) {
        if (requests == 0) return@LaunchedEffect
        leftTheApp = false
        // Some launchers put the widget on the home screen at once and only report it back, so wait for that report.
        var waited = 0L
        while (waited < 2_000 && !PinWidget.confirmedSince(requestedAt)) {
            delay(100)
            waited += 100
        }
        when {
            PinWidget.confirmedSince(requestedAt) -> Toast.makeText(context, R.string.potd_added, Toast.LENGTH_LONG).show()
            !leftTheApp -> showPinHelp = true
        }
    }
    if (showPinHelp) {
        AlertDialog(
            onDismissRequest = { showPinHelp = false },
            title = { Text(stringResource(R.string.potd_pin_help_title)) },
            text = { Text(stringResource(R.string.potd_pin_help_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showPinHelp = false
                    openSettings(context, PinWidget.permissionSettings(context))
                }) { Text(stringResource(R.string.potd_pin_help_open)) }
            },
            dismissButton = { TextButton(onClick = { showPinHelp = false }) { Text(stringResource(R.string.potd_pin_help_close)) } },
        )
    }
    // Whatever changes today's photo changes the widget too.
    LaunchedEffect(state.today?.id) { PhotoOfTheDayWidget().updateAll(context) }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        BackTitleRow(title = stringResource(R.string.potd_title), onBack = onBack)
        if (state.loading) {
            LoadingState()
            return@Column
        }
        val source = state.source
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(stringResource(R.string.potd_intro), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))

            Option(stringResource(R.string.potd_all), source.all, hint = stringResource(R.string.potd_all_hint)) {
                viewModel.update { s -> s.copy(all = it) }
            }
            Text(stringResource(R.string.potd_categories), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            for (category in WIDGET_CATEGORIES) {
                Option(category.label(), category in source.categories, enabled = !source.all) { on ->
                    viewModel.update { s -> s.copy(categories = if (on) s.categories + category else s.categories - category) }
                }
            }
            Option(stringResource(R.string.potd_favorites), source.favorites, enabled = !source.all) { on ->
                viewModel.update { s -> s.copy(favorites = on) }
            }
            if (state.albums.isNotEmpty()) {
                Text(stringResource(R.string.potd_albums), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                for (name in state.albums) {
                    Option(name, source.albums.any { it.equals(name, ignoreCase = true) }, enabled = !source.all) { on ->
                        viewModel.update { s ->
                            s.copy(albums = if (on) s.albums + name else s.albums.filterNot { it.equals(name, ignoreCase = true) }.toSet())
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Option(stringResource(R.string.potd_only_kept), source.onlyKept) { on -> viewModel.update { s -> s.copy(onlyKept = on) } }

            Spacer(Modifier.height(12.dp))
            Text(
                text = if (state.count == 0) stringResource(R.string.potd_count_zero) else stringResource(R.string.potd_count, PtBr.number(state.count)),
                style = MaterialTheme.typography.titleMedium,
            )
            state.today?.let { photo ->
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.potd_today), style = MaterialTheme.typography.titleSmall)
                AsyncImage(
                    model = photo.uri,
                    contentDescription = stringResource(R.string.widget_photo_description),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp)),
                )
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    if (PinWidget.request(context)) {
                        requestedAt = System.currentTimeMillis()
                        requests++
                    } else {
                        showPinHelp = true
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.potd_add_widget))
            }
            Text(
                text = stringResource(R.string.potd_add_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            val autostart = remember { PinWidget.autostartSettings(context) }
            if (autostart != null) {
                // Xiaomi stops a widget's buttons from waking the app unless it may start in the background.
                Text(
                    text = stringResource(R.string.potd_xiaomi_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)) {
                    OutlinedButton(onClick = { openSettings(context, autostart) }) { Text(stringResource(R.string.potd_open_autostart)) }
                    OutlinedButton(onClick = { openSettings(context, PinWidget.permissionSettings(context)) }) {
                        Text(stringResource(R.string.potd_pin_help_open))
                    }
                }
            } else {
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun Option(label: String, checked: Boolean, enabled: Boolean = true, hint: String? = null, onChange: (Boolean) -> Unit) {
    // The whole row is the target, so tapping the words works as well as tapping the box.
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.size(48.dp))
        Column(Modifier.padding(start = 4.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Opens a system settings screen; a phone that lacks it just says where to find the widget by hand. */
private fun openSettings(context: android.content.Context, intent: android.content.Intent) {
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, R.string.potd_add_unsupported, Toast.LENGTH_LONG).show()
    }
}
