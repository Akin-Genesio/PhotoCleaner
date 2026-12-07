package dev.photocleaner.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.photocleaner.R
import dev.photocleaner.domain.model.GalleryStats
import dev.photocleaner.debug.DebugTools
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.ui.common.ErrorState
import dev.photocleaner.ui.common.LoadingState
import dev.photocleaner.ui.common.label
import dev.photocleaner.ui.common.statLine
import dev.photocleaner.feature.stats.GalleryStatsViewModel
import dev.photocleaner.feature.stats.GalleryStatsViewModelFactory
import dev.photocleaner.feature.stats.StatsUiState
import dev.photocleaner.ui.common.title

/** First screen: the user picks what to review, or opens the trash. */
@Composable
fun HomeScreen(
    onOpen: (MediaFilter) -> Unit,
    onOpenMonths: () -> Unit,
    onOpenTrash: () -> Unit,
    viewModel: GalleryStatsViewModel = viewModel(factory = GalleryStatsViewModelFactory),
) {
    // Fires on first show and every time the user comes back from a review.
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val trashCount by viewModel.trashCount.collectAsStateWithLifecycle()

    when (val s = state) {
        StatsUiState.Loading -> LoadingState()
        StatsUiState.Error -> ErrorState(stringResource(R.string.stats_error), onRetry = viewModel::refresh)
        is StatsUiState.Ready -> HomeContent(s.stats, trashCount, onOpen, onOpenMonths, onOpenTrash)
    }
}

@Composable
private fun HomeContent(
    stats: GalleryStats,
    trashCount: Int,
    onOpen: (MediaFilter) -> Unit,
    onOpenMonths: () -> Unit,
    onOpenTrash: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.home_title),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                }
                TrashButton(count = trashCount, onClick = onOpenTrash)
            }
            Spacer(Modifier.height(8.dp))
        }
        item {
            HomeButton(
                title = stringResource(R.string.home_all),
                subtitle = statLine(stats.all),
                emphasized = true,
                onClick = { onOpen(MediaFilter.All) },
            )
        }
        item {
            val months = stats.months.size
            HomeButton(
                title = stringResource(R.string.home_months),
                subtitle = pluralStringResource(R.plurals.months_count, months, months),
                onClick = onOpenMonths,
            )
        }
        if (stats.categories.isNotEmpty()) {
            item {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.home_categories),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(stats.categories.entries.toList(), key = { it.key }) { (category, stat) ->
                HomeButton(
                    title = category.label(),
                    subtitle = statLine(stat),
                    onClick = { onOpen(MediaFilter.InCategory(category)) },
                )
            }
        }
        // Empty in release builds.
        item { DebugTools(Modifier.padding(top = 16.dp)) }
    }
}

/** Opens the trash; the badge shows how many photos are in it. */
@Composable
private fun TrashButton(count: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        BadgedBox(
            badge = {
                if (count > 0) Badge { Text(if (count > 999) "999+" else count.toString()) }
            },
        ) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = pluralStringResource(R.plurals.trash_button_description, count, count),
            )
        }
    }
}

@Composable
private fun HomeButton(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    emphasized: Boolean = false,
) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = if (emphasized) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}
