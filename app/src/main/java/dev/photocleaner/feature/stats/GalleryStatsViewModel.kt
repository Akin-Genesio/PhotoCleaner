package dev.photocleaner.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.photocleaner.PhotoCleanerApp
import dev.photocleaner.domain.model.GalleryStats
import dev.photocleaner.domain.repository.MediaRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface StatsUiState {
    data object Loading : StatsUiState
    data object Error : StatsUiState
    data class Ready(val stats: GalleryStats) : StatsUiState
}

/**
 * Totals per button for the home screen and the month list (two instances, one per screen).
 * Call [refresh] every time the screen becomes visible, so the counts reflect what was decided
 * on the review screen in the meantime.
 */
class GalleryStatsViewModel(
    private val repository: MediaRepository,
    trashCount: Flow<Int> = flowOf(0),
) : ViewModel() {

    private val _state = MutableStateFlow<StatsUiState>(StatsUiState.Loading)
    val state: StateFlow<StatsUiState> = _state.asStateFlow()

    /** Photos in the trash, for the badge on the home screen. Follows the database, so it needs no refresh. */
    val trashCount: StateFlow<Int> = trashCount.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private var job: Job? = null

    fun refresh() {
        // A newer refresh replaces an older one still running, so a slow result never overwrites a fresh one.
        job?.cancel()
        // Keep showing the previous counts while reloading, except after an error, where a spinner is clearer.
        if (_state.value is StatsUiState.Error) _state.value = StatsUiState.Loading
        job = viewModelScope.launch {
            try {
                _state.value = StatsUiState.Ready(repository.loadStats())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = StatsUiState.Error
            }
        }
    }
}

val GalleryStatsViewModelFactory = viewModelFactory {
    initializer {
        val app = this[APPLICATION_KEY] as PhotoCleanerApp
        GalleryStatsViewModel(app.container.mediaRepository, app.container.trashRepository.observeTrashCount())
    }
}
