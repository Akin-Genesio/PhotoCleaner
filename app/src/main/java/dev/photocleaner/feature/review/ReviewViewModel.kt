package dev.photocleaner.feature.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.model.Celebration
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.PreviousDecision
import dev.photocleaner.domain.model.MonthStat
import dev.photocleaner.domain.model.SortOrder
import dev.photocleaner.domain.model.yearMonth
import dev.photocleaner.domain.repository.FavoriteRepository
import dev.photocleaner.domain.repository.InMemoryReviewerLog
import dev.photocleaner.domain.repository.MediaRepository
import dev.photocleaner.domain.repository.SortPreference
import dev.photocleaner.domain.repository.NoFavorites
import dev.photocleaner.domain.reviewer.ReviewerProgress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import java.time.ZoneId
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
 * @param reviewer the user's level as a reviewer; after each decision it says what deserves a congratulation.
 */
class ReviewViewModel(
    private val repository: MediaRepository,
    private val filter: MediaFilter = MediaFilter.All,
    writeScope: CoroutineScope? = null,
    private val favoriteRepository: FavoriteRepository = NoFavorites,
    private val sortPreference: SortPreference = SortPreference(),
    private val reviewer: ReviewerProgress = ReviewerProgress(InMemoryReviewerLog()),
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : ViewModel() {

    /** The order the queue is shown in; the screen offers to switch it. */
    val sortOrder: StateFlow<SortOrder> get() = sortPreference.order

    fun toggleSort() = sortPreference.toggle()

    private val writeScope: CoroutineScope = writeScope ?: viewModelScope

    /** The ids marked as favourites, for the heart of the card on screen. */
    val favorites: StateFlow<Set<Long>> get() = favoriteRepository.favorites

    private val _state = MutableStateFlow<ReviewUiState>(ReviewUiState.Loading)
    val state: StateFlow<ReviewUiState> = _state.asStateFlow()

    /** True once a save failed; the review still works, but progress may not be remembered. */
    private val _saveFailed = MutableStateFlow(false)
    val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()

    /** Congratulations waiting to be shown, one at a time: a level, a month, everything. */
    private val _celebrations = MutableStateFlow<List<Celebration>>(emptyList())
    val celebrations: StateFlow<List<Celebration>> = _celebrations.asStateFlow()

    fun celebrationShown() = _celebrations.update { it.drop(1) }

    private var queue: List<MediaItem> = emptyList()
    private var total = 0

    /** Decisions recorded in earlier sessions and filters, as counted by the repository at the last [load]. */
    private var baseKept = 0
    private var baseTrashed = 0

    /** Every decision recorded before this [load], in all filters and sessions: the items reviewed so far. */
    private var baseReviewed = 0

    /** Decisions made since the last [load]. Its size is how far the queue has advanced, and it is the undo stack. */
    private val decisions = ArrayList<Decision>()
    private val index: Int get() = decisions.size
    private val kept: Int get() = baseKept + decisions.count { it == Decision.KEEP }
    private val trashed: Int get() = baseTrashed + decisions.count { it == Decision.TRASH }

    private val writes = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        // The queue follows the order the user picks: read it again whenever it changes (like the grid does).
        viewModelScope.launch { sortPreference.order.drop(1).collect { load() } }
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
                decisions.clear()
                total = loaded.total
                baseKept = loaded.kept
                baseTrashed = loaded.trashed
                baseReviewed = loaded.reviewed
                publish()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = ReviewUiState.Error
            }
        }
    }

    fun keep() = decide(Decision.KEEP)

    /** The heart of the card on screen: adds it to the favourites, or takes it out when it already is one. */
    fun toggleFavorite() {
        val item = (_state.value as? ReviewUiState.Reviewing)?.current ?: return
        favoriteRepository.toggle(listOf(item))
    }

    fun trash() = decide(Decision.TRASH)

    /** Takes back the latest decision of this session and shows that photo again. */
    fun undo() {
        if (decisions.isEmpty()) return
        val undone = decisions.removeAt(decisions.lastIndex)
        val item = queue[index]
        writes.trySend {
            repository.restoreDecisions(listOf(PreviousDecision(item, null)), within = filter)
        }
        publish()
    }

    private fun decide(decision: Decision) {
        val item = queue.getOrNull(index) ?: return
        decisions.add(decision)
        writes.trySend {
            repository.decideAll(listOf(item), decision, within = filter)
        }
        publish()
        celebrate(item)
    }

    /**
     * Asks whether the decision just made deserves a congratulation. When [item] was the last of its month in the
     * queue, the month or even the whole gallery may be done, which only the repository's totals can tell. A
     * congratulation is a bonus: a failure here is ignored.
     */
    private fun celebrate(item: MediaItem) {
        val reviewedNow = baseReviewed + decisions.size
        val month = item.yearMonth(zone())
        val monthMayBeDone = queue.getOrNull(index)?.yearMonth(zone()) != month
        viewModelScope.launch {
            try {
                var finishedMonth: MonthStat? = null
                var allDoneItems: Int? = null
                if (monthMayBeDone) {
                    flushWrites()
                    val stats = repository.loadStats()
                    finishedMonth = stats.months.firstOrNull { it.month == month && it.pending == 0 }
                    allDoneItems = stats.all.total.takeIf { it > 0 && stats.all.pending == 0 }
                }
                val found = reviewer.onProgress(reviewedNow, finishedMonth, allDoneItems)
                if (found.isNotEmpty()) _celebrations.update { it + found }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // No congratulation this time.
            }
        }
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
