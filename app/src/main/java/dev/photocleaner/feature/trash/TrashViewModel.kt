package dev.photocleaner.feature.trash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.model.TrashItem
import dev.photocleaner.domain.repository.TrashRepository
import dev.photocleaner.domain.write.MAX_WRITE_BATCH
import dev.photocleaner.domain.write.SelectionState
import dev.photocleaner.domain.write.WriteCoordinator
import dev.photocleaner.domain.write.WriteItem
import dev.photocleaner.domain.write.WriteOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Photos per delete request; see [MAX_WRITE_BATCH]. */
const val MAX_DELETE_BATCH = MAX_WRITE_BATCH

/** One-off result shown to the user once and then cleared. */
sealed interface TrashMessage {
    data class Deleted(val count: Int, val bytes: Long) : TrashMessage
    data class PartlyDeleted(val deleted: Int, val remaining: Int, val bytes: Long) : TrashMessage
    data class Restored(val count: Int) : TrashMessage

    /** The user said no to the system dialog, so nothing was deleted. */
    data object NotDeleted : TrashMessage

    /** Something failed while asking for, or recording, a deletion. */
    data object Error : TrashMessage
}

data class TrashUiState(
    val loading: Boolean = true,
    /** Most recently decided first. */
    val items: List<TrashItem> = emptyList(),
    val selected: Set<Long> = emptySet(),
    /** Total size of everything deleted for good so far. */
    val freedBytes: Long = 0,
    /** Items the screen must hand to the system's delete request right now (their type decides their address); null when none. */
    val pendingDelete: List<WriteItem>? = null,
    /** True once the screen opened the system dialog for [pendingDelete], so a recreated screen does not open a second one. */
    val requestInFlight: Boolean = false,
    /** Position in a multi-request deletion (1-based) and how many requests there are. */
    val batch: Int = 0,
    val batchCount: Int = 0,
    val message: TrashMessage? = null,
) {
    val totalBytes: Long get() = items.sumOf { it.sizeBytes }
    val deleting: Boolean get() = pendingDelete != null
}

/**
 * The trash screen's logic. It never talks to Android: to delete, it publishes the photos for the
 * next request in [TrashUiState.pendingDelete]; the screen builds the system request, shows the
 * confirmation, and reports back through [onDeleteResult]. Splitting into requests and counting what
 * really went is the [WriteCoordinator]'s job.
 *
 * @param canPrune whether the app sees the whole gallery; only then may it drop trash entries whose photo is missing.
 */
class TrashViewModel(
    private val repository: TrashRepository,
    canPrune: Boolean = true,
    batchSize: Int = MAX_DELETE_BATCH,
) : ViewModel() {

    private val selection = SelectionState()
    private val message = MutableStateFlow<TrashMessage?>(null)

    private val writes = WriteCoordinator(
        batchSize = batchSize,
        // Trust the gallery, not the dialog's result code: only photos that really left it count.
        verify = { batch ->
            val stillThere = repository.existingIds(batch.map { it.id })
            batch.filter { it.id !in stillThere }
        },
        apply = { gone -> repository.markDeleted(gone.map { it.id }) },
    )

    val state: StateFlow<TrashUiState> = combine(
        repository.observeTrash(),
        repository.observeFreedBytes(),
        selection.selected,
        writes.progress,
        message,
    ) { items, freed, picked, progress, msg ->
        val present = items.mapTo(HashSet()) { it.mediaId }
        TrashUiState(
            loading = false,
            items = items,
            // A photo that left the trash (restored, deleted, pruned) cannot stay selected.
            selected = SelectionState.within(picked, present),
            freedBytes = freed,
            pendingDelete = progress.current,
            requestInFlight = progress.inFlight,
            batch = if (progress.active) progress.index + 1 else 0,
            batchCount = progress.batches.size,
            message = msg,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, TrashUiState())

    init {
        if (canPrune) {
            viewModelScope.launch {
                try {
                    repository.pruneMissing()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Pruning is housekeeping: if the gallery cannot be read now, leave the trash as it is.
                }
            }
        }
    }

    fun toggle(id: Long) = selection.toggle(id)

    fun selectAll() = selection.selectAll(state.value.items.map { it.mediaId })

    fun clearSelection() = selection.clear()

    /** Restores the selection, or everything when nothing is selected. */
    fun restore() {
        val ids = targetItems().map { it.mediaId }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                repository.restore(ids)
                message.value = TrashMessage.Restored(ids.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message.value = TrashMessage.Error
            }
        }
    }

    /** Starts deleting the selection, or everything when nothing is selected. Does nothing while a deletion is under way. */
    fun delete() {
        writes.start(targetItems().map { WriteItem(it.mediaId, it.type, it.sizeBytes) })
    }

    /** The screen opened the system dialog for [TrashUiState.pendingDelete]. */
    fun onRequestLaunched() = writes.onRequestLaunched()

    /** The screen could not even build or show the system request. */
    fun onDeleteRequestFailed() {
        writes.reset()
        message.value = TrashMessage.Error
    }

    /** The user answered the system dialog. Only photos that really left the gallery are recorded as deleted. */
    fun onDeleteResult(allowed: Boolean) {
        viewModelScope.launch {
            try {
                val outcome = writes.onResult(allowed) ?: return@launch
                message.value = when (outcome) {
                    is WriteOutcome.Done -> TrashMessage.Deleted(outcome.applied, outcome.bytes)
                    is WriteOutcome.Partly -> TrashMessage.PartlyDeleted(outcome.applied, outcome.remaining, outcome.bytes)
                    is WriteOutcome.Declined ->
                        if (outcome.applied > 0) TrashMessage.Deleted(outcome.applied, outcome.bytes) else TrashMessage.NotDeleted
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                writes.reset()
                message.value = TrashMessage.Error
            }
        }
    }

    fun messageShown() {
        message.value = null
    }

    /** The selection in trash order, or every item in the trash when nothing is selected. */
    private fun targetItems(): List<TrashItem> {
        val items = state.value.items
        val picked = state.value.selected
        return if (picked.isEmpty()) items else items.filter { it.mediaId in picked }
    }
}
