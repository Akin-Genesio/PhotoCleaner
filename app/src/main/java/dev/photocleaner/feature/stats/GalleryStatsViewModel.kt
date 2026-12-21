// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.model.GalleryStats
import dev.photocleaner.domain.model.ReviewerLevel
import dev.photocleaner.domain.model.ReviewerStatus
import dev.photocleaner.domain.repository.InMemoryReviewerLog
import dev.photocleaner.domain.repository.MediaRepository
import dev.photocleaner.domain.reviewer.ReviewerProgress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface StatsUiState {
    data object Loading : StatsUiState
    data object Error : StatsUiState
    data class Ready(val stats: GalleryStats, val reviewer: ReviewerStatus = ReviewerStatus(ReviewerLevel.Beginner, 0)) : StatsUiState
}

/**
 * Totals per button for the home screen and the month list (two instances, one per screen).
 * Call [refresh] every time the screen becomes visible, so the counts reflect what was decided
 * on the review screen in the meantime.
 */
class GalleryStatsViewModel(
    private val repository: MediaRepository,
    private val reviewer: ReviewerProgress = ReviewerProgress(InMemoryReviewerLog()),
) : ViewModel() {

    private val _state = MutableStateFlow<StatsUiState>(StatsUiState.Loading)
    val state: StateFlow<StatsUiState> = _state.asStateFlow()

    private var job: Job? = null

    fun refresh() {
        // A newer refresh replaces an older one still running, so a slow result never overwrites a fresh one.
        job?.cancel()
        // Keep showing the previous counts while reloading, except after an error, where a spinner is clearer.
        if (_state.value is StatsUiState.Error) _state.value = StatsUiState.Loading
        job = viewModelScope.launch {
            try {
                val stats = repository.loadStats()
                val status = reviewer.status(stats.reviewed, allReviewed = stats.all.total > 0 && stats.all.pending == 0)
                _state.value = StatsUiState.Ready(stats, status)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = StatsUiState.Error
            }
        }
    }
}
