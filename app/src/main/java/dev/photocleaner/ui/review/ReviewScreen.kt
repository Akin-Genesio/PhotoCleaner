package dev.photocleaner.ui.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.photocleaner.PhotoCleanerApp
import dev.photocleaner.R
import dev.photocleaner.model.MediaFilter
import dev.photocleaner.model.MediaItem
import dev.photocleaner.ui.BackTitleRow
import dev.photocleaner.ui.LoadingState
import dev.photocleaner.ui.PtBr
import dev.photocleaner.ui.permission.MediaAccess
import dev.photocleaner.ui.theme.KeepGreen
import dev.photocleaner.ui.theme.TrashRed
import dev.photocleaner.ui.theme.UndoBlue
import dev.photocleaner.ui.title
import kotlinx.coroutines.launch

private fun reviewViewModelFactory(filter: MediaFilter) = viewModelFactory {
    initializer {
        val app = this[APPLICATION_KEY] as PhotoCleanerApp
        ReviewViewModel(app.container.mediaRepository, filter, app.container.applicationScope)
    }
}

/**
 * @param filter what was chosen on the home screen; sets the title, the queue and "X of Y reviewed".
 * @param access reloads the gallery when it changes, e.g. the user upgrades from partial to full access.
 */
@Composable
fun ReviewScreen(
    access: MediaAccess,
    filter: MediaFilter,
    onBack: () -> Unit,
    viewModel: ReviewViewModel = viewModel(factory = remember(filter) { reviewViewModelFactory(filter) }),
) {
    LaunchedEffect(access) { viewModel.load() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val saveFailed by viewModel.saveFailed.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
    ) {
        BackTitleRow(title = filter.title(), onBack = onBack) {
            when (val s = state) {
                is ReviewUiState.Reviewing -> CounterPair(s.kept, s.trashed)
                is ReviewUiState.Done -> CounterPair(s.kept, s.trashed)
                else -> Unit
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (val s = state) {
                ReviewUiState.Loading -> LoadingState()
                ReviewUiState.Empty -> Message(
                    title = stringResource(R.string.review_empty),
                    actionLabel = stringResource(R.string.action_back),
                    onAction = onBack,
                )
                ReviewUiState.Error -> Message(
                    title = stringResource(R.string.review_error),
                    actionLabel = stringResource(R.string.action_back),
                    onAction = onBack,
                )
                is ReviewUiState.Done -> Message(
                    title = stringResource(R.string.review_done_title),
                    body = stringResource(
                        R.string.review_done_summary,
                        PtBr.number(s.kept),
                        PtBr.number(s.trashed),
                    ),
                    actionLabel = if (s.canUndo) stringResource(R.string.review_undo_last) else null,
                    onAction = viewModel::undo,
                    secondaryLabel = stringResource(R.string.action_back),
                    onSecondary = onBack,
                )
                is ReviewUiState.Reviewing -> ReviewContent(
                    state = s,
                    saveFailed = saveFailed,
                    onKeep = viewModel::keep,
                    onTrash = viewModel::trash,
                    onUndo = viewModel::undo,
                )
            }
        }
    }
}

@Composable
private fun ReviewContent(
    state: ReviewUiState.Reviewing,
    saveFailed: Boolean,
    onKeep: () -> Unit,
    onTrash: () -> Unit,
    onUndo: () -> Unit,
) {
    val context = LocalContext.current
    val screen = LocalWindowInfo.current.containerSize
    val scope = rememberCoroutineScope()

    // One request builder for display and preloading: the size is part of Coil's memory-cache key,
    // so both must use the same size for the preloaded bitmap to be a cache hit.
    fun request(item: MediaItem) = ImageRequest.Builder(context)
        .data(item.uri)
        .size(screen.width, screen.height)
        .build()

    LaunchedEffect(state.upcoming) {
        val loader = SingletonImageLoader.get(context)
        state.upcoming.forEach { loader.enqueue(request(it)) }
    }

    // The state is created here, above the cards and the buttons, because both drive the same animation.
    var stackWidth by remember { mutableFloatStateOf(0f) }
    val swipe = remember(state.current.id) { SwipeCardState(widthPx = { stackWidth }) }

    // Video playback. The sound choice is kept across videos; a pause applies to one video only.
    val reviewPlayer = rememberReviewPlayer()
    var muted by rememberSaveable { mutableStateOf(true) }
    var paused by remember(state.current.id) { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false } // a video must not keep playing behind another app
    }
    val current = state.current
    LaunchedEffect(current.id) {
        if (current.isVideo) reviewPlayer.show(current.uri) else reviewPlayer.stop()
    }
    LaunchedEffect(current.id, paused, resumed) { reviewPlayer.setPlaying(current.isVideo && !paused && resumed) }
    LaunchedEffect(muted) { reviewPlayer.setMuted(muted) }

    val onDecided: (SwipeDirection) -> Unit = { direction ->
        when (direction) {
            SwipeDirection.Right -> onKeep()
            SwipeDirection.Left -> onTrash()
        }
    }
    fun commit(direction: SwipeDirection) {
        scope.launch { swipe.swipe(direction)?.let(onDecided) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = stringResource(
                R.string.review_progress,
                PtBr.number(state.reviewed),
                PtBr.number(state.total),
            ),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        LinearProgressIndicator(
            progress = { state.reviewed.toFloat() / state.total },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )
        if (saveFailed) {
            Text(
                text = stringResource(R.string.review_save_failed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .onSizeChanged { stackWidth = it.width.toFloat() },
        ) {
            // Bottom card first. The stable key keeps the composition of the card that moves up from
            // "next" to "current", so its image is already on screen and nothing flickers.
            for (item in listOfNotNull(state.upcoming.firstOrNull(), state.current)) {
                key(item.id) {
                    val isTop = item.id == state.current.id
                    SwipeCard(swipe = swipe, isTop = isTop, onSwiped = onDecided) {
                        val poster = remember(item.id, screen) { request(item) }
                        val position = PtBr.number(state.position)
                        val total = PtBr.number(state.total)
                        if (item.isVideo) {
                            VideoCardContent(
                                item = item,
                                poster = poster,
                                description = if (isTop) {
                                    stringResource(R.string.video_card_description, position, total, PtBr.duration(item.durationMillis))
                                } else {
                                    null
                                },
                                isTop = isTop,
                                player = reviewPlayer,
                                muted = muted,
                                onToggleMuted = { muted = !muted },
                                paused = paused,
                                onTogglePaused = { paused = !paused },
                            )
                        } else {
                            AsyncImage(
                                model = poster,
                                contentDescription = if (isTop) {
                                    stringResource(R.string.review_photo_description, position, total)
                                } else {
                                    null
                                },
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DecisionButton(
                onClick = { commit(SwipeDirection.Left) },
                enabled = !swipe.isBusy,
                color = TrashRed,
                icon = Icons.Default.Close,
                description = stringResource(R.string.action_trash),
            )
            UndoButton(
                onClick = onUndo,
                canUndo = state.canUndo,
                busy = swipe.isBusy,
            )
            DecisionButton(
                onClick = { commit(SwipeDirection.Right) },
                enabled = !swipe.isBusy,
                color = KeepGreen,
                icon = Icons.Default.Check,
                description = stringResource(R.string.action_keep),
            )
        }
    }
}

@Composable
private fun DecisionButton(
    onClick: () -> Unit,
    enabled: Boolean,
    color: Color,
    icon: ImageVector,
    description: String,
) {
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(76.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = color,
            contentColor = Color.White,
            // Stay colored while the card flies out; a grey flash between photos looks like a glitch.
            disabledContainerColor = color,
            disabledContentColor = Color.White,
        ),
    ) {
        Icon(icon, contentDescription = description, modifier = Modifier.size(36.dp))
    }
}

/**
 * Smaller than the decision buttons: it is a correction, not the main action.
 *
 * Only [canUndo] changes how it looks (dimmed when there is nothing to undo). While [busy], the card
 * is flying out and a tap must be ignored, but the button keeps its normal look: dimming it for those
 * ~240 ms made it flash on every keep/trash, as if it had been pressed.
 */
@Composable
private fun UndoButton(
    onClick: () -> Unit,
    canUndo: Boolean,
    busy: Boolean,
) {
    FilledIconButton(
        onClick = onClick,
        enabled = canUndo && !busy,
        modifier = Modifier.size(56.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = UndoBlue,
            contentColor = Color.White,
            disabledContainerColor = if (canUndo) UndoBlue else UndoBlue.copy(alpha = 0.38f),
            disabledContentColor = if (canUndo) Color.White else Color.White.copy(alpha = 0.6f),
        ),
    ) {
        Icon(
            imageVector = UndoIcon,
            contentDescription = stringResource(R.string.action_undo),
            modifier = Modifier.size(28.dp),
        )
    }
}

/** Totals over every session and filter: kept so far, and sent to the trash. */
@Composable
private fun CounterPair(kept: Int, trashed: Int) {
    Row(
        modifier = Modifier.padding(end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Counter(count = kept, color = KeepGreen, icon = Icons.Default.Check)
        Counter(count = trashed, color = TrashRed, icon = Icons.Default.Close)
    }
}

@Composable
private fun Counter(
    count: Int,
    color: Color,
    icon: ImageVector,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Text(text = PtBr.number(count), color = color, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Message(
    title: String,
    body: String? = null,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        if (body != null) {
            Spacer(Modifier.height(8.dp))
            Text(text = body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
        if (actionLabel != null) {
            Spacer(Modifier.height(24.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
        if (secondaryLabel != null) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onSecondary) { Text(secondaryLabel) }
        }
    }
}
