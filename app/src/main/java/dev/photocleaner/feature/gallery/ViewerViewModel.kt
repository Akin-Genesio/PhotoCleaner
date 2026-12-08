package dev.photocleaner.feature.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.repository.MediaRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ViewerUiState(
    val loading: Boolean = true,
    val error: Boolean = false,
    /** The items of the chosen filter that are not in the trash, newest first: what the user swipes through. */
    val items: List<MediaItem> = emptyList(),
    /** Where the viewer opens: the position of the item that was tapped. */
    val startIndex: Int = 0,
    val decisions: Map<Long, Decision> = emptyMap(),
    /** True once a decision could not be saved. */
    val saveFailed: Boolean = false,
)

/**
 * Full-screen viewer behind the grid: opens at the item that was tapped, swipes through the items of
 * the same filter, and lets the user send the current one to the trash or keep it.
 *
 * @param startId the item to open at; an id that is no longer there opens the first item.
 * @param writeScope where decisions are saved; it should outlive this ViewModel.
 */
class ViewerViewModel(
    private val repository: MediaRepository,
    private val filter: MediaFilter,
    private val startId: Long,
    writeScope: CoroutineScope? = null,
) : ViewModel() {

    private val writeScope: CoroutineScope = writeScope ?: viewModelScope

    private class Loaded(val items: List<MediaItem>)

    private val loaded = MutableStateFlow<Loaded?>(null)
    private val failed = MutableStateFlow(false)
    private val saveFailed = MutableStateFlow(false)

    val state: StateFlow<ViewerUiState> = combine(
        loaded,
        failed,
        repository.observeDecisions(),
        saveFailed,
    ) { load, error, decisions, saveError ->
        // The same set as the grid: what is in the trash is not shown, so trashing the item on screen makes it leave.
        val shown = load?.items.orEmpty().filter { decisions[it.id] != Decision.TRASH }
        ViewerUiState(
            loading = load == null && !error,
            error = error,
            items = shown,
            startIndex = shown.indexOfFirst { it.id == startId }.coerceAtLeast(0),
            decisions = decisions,
            saveFailed = saveError,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ViewerUiState())

    init {
        load()
    }

    fun load() {
        failed.value = false
        viewModelScope.launch {
            try {
                val items = repository.loadAll(filter)
                loaded.value = Loaded(items)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed.value = true
            }
        }
    }

    fun trash(item: MediaItem) = decide(item, Decision.TRASH)

    fun keep(item: MediaItem) = decide(item, Decision.KEEP)

    private fun decide(item: MediaItem, decision: Decision) {
        writeScope.launch {
            try {
                repository.decideAll(listOf(item), decision)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                saveFailed.value = true
            }
        }
    }
}
