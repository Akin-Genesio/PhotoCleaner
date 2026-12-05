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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import dev.photocleaner.PhotoCleanerApp
import dev.photocleaner.R
import dev.photocleaner.model.MediaItem
import dev.photocleaner.ui.permission.MediaAccess
import dev.photocleaner.ui.theme.KeepGreen
import dev.photocleaner.ui.theme.TrashRed
import kotlinx.coroutines.launch

private val ReviewViewModelFactory = viewModelFactory {
    initializer {
        val app = this[APPLICATION_KEY] as PhotoCleanerApp
        ReviewViewModel(app.container.mediaSource)
    }
}

/**
 * @param access reloads the gallery when it changes, e.g. the user upgrades from partial to full access.
 */
@Composable
fun ReviewScreen(
    access: MediaAccess,
    viewModel: ReviewViewModel = viewModel(factory = ReviewViewModelFactory),
) {
    LaunchedEffect(access) { viewModel.load() }
    val state by viewModel.state.collectAsStateWithLifecycle()

    when (val s = state) {
        ReviewUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        ReviewUiState.Empty -> Message(stringResource(R.string.review_empty))
        ReviewUiState.Error -> Message(stringResource(R.string.review_error))
        is ReviewUiState.Done -> Message(
            title = stringResource(R.string.review_done_title),
            body = stringResource(R.string.review_done_summary, s.kept, s.trashed),
        )
        is ReviewUiState.Reviewing -> ReviewContent(
            state = s,
            onKeep = viewModel::keep,
            onTrash = viewModel::trash,
        )
    }
}

@Composable
private fun ReviewContent(
    state: ReviewUiState.Reviewing,
    onKeep: () -> Unit,
    onTrash: () -> Unit,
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

    val onDecided: (SwipeDirection) -> Unit = { direction ->
        when (direction) {
            SwipeDirection.Right -> onKeep()
            SwipeDirection.Left -> onTrash()
        }
    }
    fun commit(direction: SwipeDirection) {
        scope.launch { swipe.swipe(direction)?.let(onDecided) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.review_position, state.position, state.total),
                style = MaterialTheme.typography.titleMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Counter(count = state.kept, color = KeepGreen, icon = Icons.Default.Check)
                Counter(count = state.trashed, color = TrashRed, icon = Icons.Default.Close)
            }
        }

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
                    SwipeCard(
                        model = remember(item.id, screen) { request(item) },
                        contentDescription = if (isTop) {
                            stringResource(R.string.review_photo_description, state.position, state.total)
                        } else {
                            null
                        },
                        swipe = swipe,
                        isTop = isTop,
                        onSwiped = onDecided,
                    )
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

@Composable
private fun Counter(
    count: Int,
    color: Color,
    icon: ImageVector,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Text(text = count.toString(), color = color, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Message(title: String, body: String? = null) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        if (body != null) {
            Spacer(Modifier.height(8.dp))
            Text(text = body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
    }
}
