package dev.photocleaner.feature.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.PreviousDecision
import dev.photocleaner.domain.repository.AlbumRepository
import dev.photocleaner.domain.repository.FavoriteRepository
import dev.photocleaner.domain.repository.MediaRepository
import dev.photocleaner.domain.repository.NoAlbumRepository
import dev.photocleaner.domain.repository.NoFavorites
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
    private val favoriteRepository: FavoriteRepository = NoFavorites,
    private val albumRepository: AlbumRepository = NoAlbumRepository,
) : ViewModel() {

    private val writeScope: CoroutineScope = writeScope ?: viewModelScope

    /** The ids marked as favourites, for the heart of the card on screen. */
    val favorites: StateFlow<Set<Long>> get() = favoriteRepository.favorites

    private val _state = MutableStateFlow<ReviewUiState>(ReviewUiState.Loading)
    val state: StateFlow<ReviewUiState> = _state.asStateFlow()

    /** True once a save failed; the review still works, but progress may not be remembered. */
    private val _saveFailed = MutableStateFlow(false)
    val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()

    private var queue: List<MediaItem> = emptyList()
    private var total = 0

    /** Decisions recorded in earlier sessions and filters, as counted by the repository at the last [load]. */
    private var baseKept = 0
    private var baseTrashed = 0

    /** Decisions made since the last [load]. Its size is how far the queue has advanced, and it is the undo stack. */
    private val decisions = ArrayList<Decision>()
    private val index: Int get() = decisions.size
    private val kept: Int get() = baseKept + decisions.count { it == Decision.KEEP }
    private val trashed: Int get() = baseTrashed + decisions.count { it == Decision.TRASH }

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
                decisions.clear()
                total = loaded.total
                baseKept = loaded.kept
                baseTrashed = loaded.trashed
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
        favoriteRepository.set(listOf(item), favorite = item.id !in favoriteRepository.favorites.value)
    }

    fun trash() = decide(Decision.TRASH)

    /** Takes back the latest decision of this session and shows that photo again. */
    fun undo() {
        if (decisions.isEmpty()) return
        val undone = decisions.removeAt(decisions.lastIndex)
        val item = queue[index]
        writes.trySend {
            repository.restoreDecisions(listOf(PreviousDecision(item, null)))
            // Sending to the trash from an album also took the item out of it: undoing puts it back.
            if (undone == Decision.TRASH && filter is MediaFilter.InAlbum) albumRepository.add(filter.name, listOf(item))
        }
        publish()
    }

    private fun decide(decision: Decision) {
        val item = queue.getOrNull(index) ?: return
        decisions.add(decision)
        writes.trySend {
            repository.decideAll(listOf(item), decision)
            // In an album, sending to the trash also takes the item out of the album.
            if (decision == Decision.TRASH && filter is MediaFilter.InAlbum) albumRepository.remove(filter.name, listOf(item))
        }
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
