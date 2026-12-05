package dev.photocleaner.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.data.media.MediaSource
import dev.photocleaner.model.Decision
import dev.photocleaner.model.MediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

const val UPCOMING_COUNT = 3

sealed interface ReviewUiState {
    data object Loading : ReviewUiState
    data object Empty : ReviewUiState
    data object Error : ReviewUiState
    data class Done(val kept: Int, val trashed: Int) : ReviewUiState
    data class Reviewing(
        val current: MediaItem,
        /** Up to [UPCOMING_COUNT] photos after [current]: the first is the card underneath, all are preloaded. */
        val upcoming: List<MediaItem>,
        val position: Int,
        val total: Int,
        val kept: Int,
        val trashed: Int,
    ) : ReviewUiState
}

/**
 * Walks the gallery one photo at a time. Decisions live in memory only for now; Phase 3 persists them.
 * Call [load] whenever the set of readable photos may have changed (first start, permission change).
 */
class ReviewViewModel(private val source: MediaSource) : ViewModel() {

    private val _state = MutableStateFlow<ReviewUiState>(ReviewUiState.Loading)
    val state: StateFlow<ReviewUiState> = _state.asStateFlow()

    private val decisions = HashMap<Long, Decision>()
    private var queue: List<MediaItem> = emptyList()
    private var index = 0
    private var total = 0
    private var kept = 0
    private var trashed = 0

    fun load() {
        viewModelScope.launch {
            try {
                val items = source.loadImages()
                // Photos already decided in this session do not come back after a reload.
                queue = items.filter { it.id !in decisions }
                index = 0
                total = items.size
                publish()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = ReviewUiState.Error
            }
        }
    }

    fun keep() = decide(Decision.KEEP)

    fun trash() = decide(Decision.TRASH)

    private fun decide(decision: Decision) {
        val item = queue.getOrNull(index) ?: return
        decisions[item.id] = decision
        when (decision) {
            Decision.KEEP -> kept++
            Decision.TRASH -> trashed++
        }
        index++
        publish()
    }

    private fun publish() {
        _state.value = when {
            total == 0 -> ReviewUiState.Empty
            index >= queue.size -> ReviewUiState.Done(kept, trashed)
            else -> ReviewUiState.Reviewing(
                current = queue[index],
                upcoming = queue.subList(index + 1, minOf(queue.size, index + 1 + UPCOMING_COUNT)).toList(),
                // Photos decided before a reload count as already reviewed.
                position = total - queue.size + index + 1,
                total = total,
                kept = kept,
                trashed = trashed,
            )
        }
    }
}
