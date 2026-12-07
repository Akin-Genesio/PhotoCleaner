package dev.photocleaner.feature.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.repository.MediaRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

const val UPCOMING_COUNT = 3

sealed interface ReviewUiState {
    data object Loading : ReviewUiState
    data object Empty : ReviewUiState
    data object Error : ReviewUiState
    data class Done(val kept: Int, val trashed: Int, val canUndo: Boolean) : ReviewUiState
    data class Reviewing(
        val current: MediaItem,
        /** Up to [UPCOMING_COUNT] photos after [current]: the first is the card underneath, all are preloaded. */
        val upcoming: List<MediaItem>,
        /** Photos of the current gallery that already have a decision. */
        val reviewed: Int,
        val total: Int,
        val kept: Int,
        val trashed: Int,
        val canUndo: Boolean,
    ) : ReviewUiState {
        /** 1-based number of [current] among all photos, for accessibility descriptions. */
        val position: Int get() = reviewed + 1
    }
}

/**
 * Walks the gallery one photo at a time and remembers every decision.
 *
 * The screen updates immediately; saving happens behind it, in order, on a single queue. Order
 * matters: "keep" followed by "undo" must never reach the database as "undo" then "keep".
 *
 * Call [load] whenever the set of readable photos may have changed (first start, permission change).
 *
 * @param filter what the user chose on the home screen; only those photos are queued.
 * @param writeScope where saves run. It should outlive this ViewModel, which is discarded as soon as
 *   the user goes back; defaults to the ViewModel's own scope for tests.
 */
class ReviewViewModel(
    private val repository: MediaRepository,
    private val filter: MediaFilter = MediaFilter.All,
    writeScope: CoroutineScope? = null,
) : ViewModel() {

    private val writeScope: CoroutineScope = writeScope ?: viewModelScope

    private val _state = MutableStateFlow<ReviewUiState>(ReviewUiState.Loading)
    val state: StateFlow<ReviewUiState> = _state.asStateFlow()

    /** True once a save failed; the review still works, but progress may not be remembered. */
    private val _saveFailed = MutableStateFlow(false)
    val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()

    private var queue: List<MediaItem> = emptyList()
    private var index = 0
    private var total = 0
    private var kept = 0
    private var trashed = 0

    /** Decisions made since the last [load]; its size always equals [index], so it is also the undo stack. */
    private val decisions = ArrayList<Decision>()

    private val writes = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        this.writeScope.launch {
            for (write in writes) {
                try {
                    write()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // One failed write must not stop the queue, or every later decision would be lost too.
                    _saveFailed.value = true
                }
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            try {
                flushWrites()
                val loaded = repository.loadQueue(filter)
                queue = loaded.pending
                index = 0
                decisions.clear()
                total = loaded.total
                kept = loaded.kept
                trashed = loaded.trashed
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

    /** Takes back the latest decision of this session and shows that photo again. */
    fun undo() {
        if (index == 0) return
        index--
        val decision = decisions.removeAt(decisions.lastIndex)
        val item = queue[index]
        when (decision) {
            Decision.KEEP -> kept--
            Decision.TRASH -> trashed--
            Decision.DELETED -> Unit // the review screen never makes this decision
        }
        writes.trySend { repository.undo(item) }
        publish()
    }

    private fun decide(decision: Decision) {
        val item = queue.getOrNull(index) ?: return
        decisions.add(decision)
        index++
        when (decision) {
            Decision.KEEP -> kept++
            Decision.TRASH -> trashed++
            Decision.DELETED -> Unit // the review screen never makes this decision
        }
        writes.trySend { repository.decide(item, decision) }
        publish()
    }

    /** Waits until every save queued so far has run, so a reload never reads half-written progress. */
    private suspend fun flushWrites() {
        val flushed = CompletableDeferred<Unit>()
        writes.trySend { flushed.complete(Unit) }
        flushed.await()
    }

    private fun publish() {
        _state.value = when {
            total == 0 -> ReviewUiState.Empty
            index >= queue.size -> ReviewUiState.Done(kept, trashed, canUndo = index > 0)
            else -> ReviewUiState.Reviewing(
                current = queue[index],
                upcoming = queue.subList(index + 1, minOf(queue.size, index + 1 + UPCOMING_COUNT)).toList(),
                // Photos decided before this load count as already reviewed.
                reviewed = total - queue.size + index,
                total = total,
                kept = kept,
                trashed = trashed,
                canUndo = index > 0,
            )
        }
    }
}
