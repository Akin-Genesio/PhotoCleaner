package dev.photocleaner.feature.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.MonthSection
import dev.photocleaner.domain.model.PreviousDecision
import dev.photocleaner.domain.model.sectionsByMonth
import dev.photocleaner.domain.repository.DEFAULT_GRID_COLUMNS
import dev.photocleaner.domain.repository.GallerySettings
import dev.photocleaner.domain.repository.MAX_GRID_COLUMNS
import dev.photocleaner.domain.repository.MIN_GRID_COLUMNS
import dev.photocleaner.domain.repository.MediaRepository
import dev.photocleaner.domain.write.SelectionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId

/** One-off result shown to the user once and then cleared. */
sealed interface GalleryMessage {
    /** [count] items were sent to the trash; the message offers to undo it. */
    data class Trashed(val count: Int) : GalleryMessage

    /** [count] items were marked as kept; the message offers to undo it. */
    data class Kept(val count: Int) : GalleryMessage

    data object Error : GalleryMessage
}

data class GalleryUiState(
    val loading: Boolean = true,
    val error: Boolean = false,
    /** Every item of the chosen filter that is not in the trash, newest first. Kept items stay, marked. */
    val items: List<MediaItem> = emptyList(),
    val sections: List<MonthSection> = emptyList(),
    /** Decision of every decided item; items not in the map have none. */
    val decisions: Map<Long, Decision> = emptyMap(),
    val selected: Set<Long> = emptySet(),
    /** Kept and trashed over all sessions and filters, like the counters of the swipe mode. */
    val kept: Int = 0,
    val trashed: Int = 0,
    /** Columns of the grid; the user changes it by pinching, and it is remembered. */
    val columns: Int = DEFAULT_GRID_COLUMNS,
    val message: GalleryMessage? = null,
) {
    val selecting: Boolean get() = selected.isNotEmpty()
}

/**
 * The grid mode of a choice (all, a category, a month): every item at a glance, with a way to tick
 * several and send them to the trash or mark them as kept, undoably. It never talks to Android.
 *
 * Call [load] whenever the grid is shown, so it reflects what changed in the swipe mode.
 *
 * @param settings where the zoom level of the grid is remembered between openings.
 * @param writeScope where decisions are saved. It should outlive this ViewModel, which is discarded as
 *   soon as the user leaves the screen; defaults to the ViewModel's own scope for tests.
 * @param computation where grouping thousands of items by month runs.
 */
class GalleryViewModel(
    private val repository: MediaRepository,
    private val filter: MediaFilter,
    private val settings: GallerySettings,
    writeScope: CoroutineScope? = null,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val writeScope: CoroutineScope = writeScope ?: viewModelScope

    private sealed interface Loaded {
        data object Loading : Loaded
        data object Failed : Loaded
        class Ready(val items: List<MediaItem>, val sections: List<MonthSection>) : Loaded {
            val ids: Set<Long> = items.mapTo(HashSet()) { it.id }
        }
    }

    private val loaded = MutableStateFlow<Loaded>(Loaded.Loading)
    private val selection = SelectionState()
    private val message = MutableStateFlow<GalleryMessage?>(null)
    private val columns = MutableStateFlow(settings.columns)

    /** What the latest bulk decision replaced, for [undoLast]. */
    private var lastBatch: List<PreviousDecision> = emptyList()

    val state: StateFlow<GalleryUiState> = combine(
        loaded,
        repository.observeDecisions(),
        selection.selected,
        message,
        columns,
    ) { load, decisions, picked, msg, cols ->
        val kept = decisions.values.count { it == Decision.KEEP }
        val trashed = decisions.values.count { it == Decision.TRASH }
        // What is in the trash does not show in the grid: sending an item there makes it leave, and undoing brings it back.
        val inTrash = decisions.filterValues { it == Decision.TRASH }.keys
        when (load) {
            Loaded.Loading -> GalleryUiState(loading = true, decisions = decisions, kept = kept, trashed = trashed, columns = cols, message = msg)
            Loaded.Failed -> GalleryUiState(loading = false, error = true, decisions = decisions, kept = kept, trashed = trashed, columns = cols, message = msg)
            is Loaded.Ready -> GalleryUiState(
                loading = false,
                items = if (inTrash.isEmpty()) load.items else load.items.filter { it.id !in inTrash },
                sections = if (inTrash.isEmpty()) load.sections else load.sections.mapNotNull { section ->
                    val shown = section.items.filter { it.id !in inTrash }
                    if (shown.isEmpty()) null else MonthSection(section.month, shown)
                },
                decisions = decisions,
                // An item that left the gallery, or went to the trash, cannot stay selected.
                selected = SelectionState.within(picked, load.ids).filterTo(HashSet()) { it !in inTrash },
                kept = kept,
                trashed = trashed,
                columns = cols,
                message = msg,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, GalleryUiState())

    fun load() {
        viewModelScope.launch {
            // Keep showing the grid while it reloads, except after an error, where a spinner is clearer.
            if (loaded.value is Loaded.Failed) loaded.value = Loaded.Loading
            try {
                val items = repository.loadAll(filter)
                val sections = withContext(computation) { sectionsByMonth(items, zone()) }
                loaded.value = Loaded.Ready(items, sections)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loaded.value = Loaded.Failed
            }
        }
    }

    fun toggle(id: Long) = selection.toggle(id)

    /** Zooms the grid to [count] columns (kept within the allowed range) and remembers it. */
    fun setColumns(count: Int) {
        val clamped = count.coerceIn(MIN_GRID_COLUMNS, MAX_GRID_COLUMNS)
        settings.columns = clamped
        columns.value = clamped
    }

    /** Ticks everything the grid shows (not what is in the trash). */
    fun selectAll() {
        selection.selectAll(state.value.items.map { it.id })
    }

    fun clearSelection() = selection.clear()

    fun trashSelected() = decideSelected(Decision.TRASH)

    fun keepSelected() = decideSelected(Decision.KEEP)

    /** Takes back the latest "send to trash" or "keep", restoring what each item had before. */
    fun undoLast() {
        val batch = lastBatch
        if (batch.isEmpty()) return
        lastBatch = emptyList()
        message.value = null
        writeScope.launch {
            try {
                repository.restoreDecisions(batch)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message.value = GalleryMessage.Error
            }
        }
    }

    fun messageShown() {
        message.value = null
    }

    private fun decideSelected(decision: Decision) {
        val ready = loaded.value as? Loaded.Ready ?: return
        val picked = selection.selected.value
        val items = ready.items.filter { it.id in picked }
        if (items.isEmpty()) return
        selection.clear()
        writeScope.launch {
            try {
                lastBatch = repository.decideAll(items, decision)
                message.value = if (decision == Decision.TRASH) GalleryMessage.Trashed(items.size) else GalleryMessage.Kept(items.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message.value = GalleryMessage.Error
            }
        }
    }
}
