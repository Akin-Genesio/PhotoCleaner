package dev.photocleaner.feature.review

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
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.feature.permission.MediaAccess
import dev.photocleaner.platform.uri
import dev.photocleaner.ui.common.BackTitleRow
import dev.photocleaner.ui.common.LoadingState
import dev.photocleaner.ui.common.PtBr
import dev.photocleaner.ui.common.title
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
        ReviewProgress(reviewed = state.reviewed, total = state.total, saveFailed = saveFailed)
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

        ReviewActions(
            canUndo = state.canUndo,
            busy = swipe.isBusy,
            onTrash = { commit(SwipeDirection.Left) },
            onUndo = onUndo,
            onKeep = { commit(SwipeDirection.Right) },
        )
    }
}

/** Totals over every session and filter: kept so far, and sent to the trash. */

