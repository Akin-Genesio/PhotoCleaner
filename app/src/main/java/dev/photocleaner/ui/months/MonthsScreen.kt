package dev.photocleaner.ui.months

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.photocleaner.R
import dev.photocleaner.data.MonthStat
import dev.photocleaner.data.groupedByYear
import dev.photocleaner.ui.BackTitleRow
import dev.photocleaner.ui.ErrorState
import dev.photocleaner.ui.LoadingState
import dev.photocleaner.ui.PtBr
import dev.photocleaner.ui.statLine
import dev.photocleaner.ui.stats.GalleryStatsViewModel
import dev.photocleaner.ui.stats.GalleryStatsViewModelFactory
import dev.photocleaner.ui.stats.StatsUiState
import java.time.YearMonth

/** Months that have photos, newest first, grouped under their year. */
@Composable
fun MonthsScreen(
    onBack: () -> Unit,
    onOpenMonth: (YearMonth) -> Unit,
    viewModel: GalleryStatsViewModel = viewModel(factory = GalleryStatsViewModelFactory),
) {
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
    ) {
        BackTitleRow(title = stringResource(R.string.home_months), onBack = onBack)
        when (val s = state) {
            StatsUiState.Loading -> LoadingState()
            StatsUiState.Error -> ErrorState(stringResource(R.string.stats_error), onRetry = viewModel::refresh)
            is StatsUiState.Ready -> {
                val years = remember(s.stats.months) { s.stats.months.groupedByYear() }
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    years.forEach { (year, months) ->
                        item(key = "year-$year") {
                            Text(
                                text = year.toString(),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
                            )
                        }
                        items(months, key = { it.month.toString() }) { stat ->
                            MonthRow(stat, onClick = { onOpenMonth(stat.month) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthRow(stat: MonthStat, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(PtBr.monthName(stat.month)) },
        supportingContent = { Text(statLine(stat.total, stat.pending)) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
