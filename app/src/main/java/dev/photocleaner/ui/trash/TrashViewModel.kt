package dev.photocleaner.ui.trash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.data.TrashItem
import dev.photocleaner.data.TrashRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Photos per delete request. Android passes the photo addresses through Binder, whose limit is about
 * 1 MB for the whole transaction; this keeps a request far below it. A larger trash is deleted in
 * several requests, one system dialog each.
 */
const val MAX_DELETE_BATCH = 1000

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
    val pendingDelete: List<TrashItem>? = null,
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
 * confirmation, and reports back through [onDeleteResult].
 *
 * @param canPrune whether the app sees the whole gallery; only then may it drop trash entries whose photo is missing.
 */
class TrashViewModel(
    private val repository: TrashRepository,
    canPrune: Boolean = true,
    private val batchSize: Int = MAX_DELETE_BATCH,
) : ViewModel() {

    private val selected = MutableStateFlow<Set<Long>>(emptySet())
    private val deletion = MutableStateFlow(Deletion())
    private val message = MutableStateFlow<TrashMessage?>(null)

    val state: StateFlow<TrashUiState> = combine(
        repository.observeTrash(),
        repository.observeFreedBytes(),
        selected,
        deletion,
        message,
    ) { items, freed, picked, del, msg ->
        val present = items.mapTo(HashSet()) { it.mediaId }
        TrashUiState(
            loading = false,
            items = items,
            // A photo that left the trash (restored, deleted, pruned) cannot stay selected.
            selected = picked.filterTo(HashSet()) { it in present },
            freedBytes = freed,
            pendingDelete = del.current,
            requestInFlight = del.inFlight,
            batch = if (del.active) del.index + 1 else 0,
            batchCount = del.batches.size,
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

    fun toggle(id: Long) = selected.update { if (id in it) it - id else it + id }

    fun selectAll() {
        selected.value = state.value.items.mapTo(HashSet()) { it.mediaId }
    }

    fun clearSelection() {
        selected.value = emptySet()
    }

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
        val items = targetItems()
        if (items.isEmpty() || deletion.value.active) return
        deletion.value = Deletion(batches = items.chunked(batchSize))
    }

    /** The screen opened the system dialog for [TrashUiState.pendingDelete]. */
    fun onRequestLaunched() = deletion.update { it.copy(inFlight = true) }

    /** The screen could not even build or show the system request. */
    fun onDeleteRequestFailed() {
        deletion.value = Deletion()
        message.value = TrashMessage.Error
    }

    /** The user answered the system dialog. Only photos that really left the gallery are recorded as deleted. */
    fun onDeleteResult(allowed: Boolean) {
        val current = deletion.value
        val batch = current.current ?: return
        viewModelScope.launch {
            try {
                if (!allowed) {
                    deletion.value = Deletion()
                    message.value = if (current.deleted > 0) {
                        TrashMessage.Deleted(current.deleted, current.bytes)
                    } else {
                        TrashMessage.NotDeleted
                    }
                    return@launch
                }

                // Trust the gallery, not the dialog's result code: record only what is really gone.
                val stillThere = repository.existingIds(batch.map { it.mediaId })
                val gone = batch.filter { it.mediaId !in stillThere }
                repository.markDeleted(gone.map { it.mediaId })

                val updated = current.copy(
                    deleted = current.deleted + gone.size,
                    remaining = current.remaining + (batch.size - gone.size),
                    bytes = current.bytes + gone.sumOf { it.sizeBytes },
                    index = current.index + 1,
                    inFlight = false,
                )
                if (updated.index < updated.batches.size) {
                    deletion.value = updated
                } else {
                    deletion.value = Deletion()
                    message.value = if (updated.remaining == 0) {
                        TrashMessage.Deleted(updated.deleted, updated.bytes)
                    } else {
                        TrashMessage.PartlyDeleted(updated.deleted, updated.remaining, updated.bytes)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                deletion.value = Deletion()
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

    /** Progress of a deletion split into requests; [deleted], [remaining] and [bytes] add up across them. */
    private data class Deletion(
        val batches: List<List<TrashItem>> = emptyList(),
        val index: Int = 0,
        val inFlight: Boolean = false,
        val deleted: Int = 0,
        val remaining: Int = 0,
        val bytes: Long = 0,
    ) {
        val active: Boolean get() = batches.isNotEmpty()
        val current: List<TrashItem>? get() = batches.getOrNull(index)
    }
}
