// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.domain.write

import dev.photocleaner.domain.model.MediaType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Android passes the addresses of a write request through Binder, whose limit is about 1 MB for the
 * whole transaction; this keeps a request far below it. A larger set is written in several
 * requests, one system dialog each.
 */
const val MAX_WRITE_BATCH = 1000

/** What a write request does to the media files. Moving to an album joins in a later phase. */
sealed interface MediaWrite {
    /** Deletes for good; the system shows its confirmation (unless the app manages media, see `canManageMedia`). */
    data object Delete : MediaWrite

    /** Marks the files as favourites ([value] true) or takes the mark off. */
    data class Favorite(val value: Boolean) : MediaWrite
}

/** A file a write applies to: its id and type address it, its size feeds the "space freed" total. */
data class WriteItem(val id: Long, val type: MediaType, val sizeBytes: Long)

/** Progress of a write split into requests; [applied], [remaining] and [bytes] add up across them. */
data class WriteProgress(
    /** What is being written; null while nothing is. */
    val write: MediaWrite? = null,
    val batches: List<List<WriteItem>> = emptyList(),
    val index: Int = 0,
    /** True once [WriteCoordinator.takeRequest] handed [current] to the screen, so a recreated screen does not open a second dialog. */
    val inFlight: Boolean = false,
    val applied: Int = 0,
    val remaining: Int = 0,
    val bytes: Long = 0,
) {
    val active: Boolean get() = batches.isNotEmpty()
    val current: List<WriteItem>? get() = batches.getOrNull(index)
}

/** How a write ended, once no request is left to ask. */
sealed interface WriteOutcome {
    /** Every file changed. */
    data class Done(val applied: Int, val bytes: Long) : WriteOutcome

    /** The system accepted, but some files were not changed. */
    data class Partly(val applied: Int, val remaining: Int, val bytes: Long) : WriteOutcome

    /** The user said no to a request; earlier requests may already have been applied. */
    data class Declined(val applied: Int, val bytes: Long) : WriteOutcome
}

/**
 * Splits a write into system requests and keeps count of what really changed. It never talks to
 * Android: the screen shows the system dialog for [WriteProgress.current] and reports the answer.
 *
 * @param settle records what the gallery confirms really changed in a request of the given write and returns
 *   those files. The dialog's result code is not trusted: only what the gallery shows is recorded.
 */
class WriteCoordinator(
    private val batchSize: Int = MAX_WRITE_BATCH,
    private val settle: suspend (MediaWrite, List<WriteItem>) -> List<WriteItem>,
) {
    private val _progress = MutableStateFlow(WriteProgress())
    val progress: StateFlow<WriteProgress> = _progress

    val active: Boolean get() = _progress.value.active

    /** Starts [write] on [items]. Does nothing while another is under way or when there is nothing to write. */
    fun start(write: MediaWrite, items: List<WriteItem>) {
        if (items.isEmpty() || active) return
        _progress.value = WriteProgress(write = write, batches = items.chunked(batchSize))
    }

    /**
     * Hands out the request to show now and marks it as shown, so a recreated screen cannot open a
     * second dialog for it. Null when there is none, or when it is already on screen.
     */
    fun takeRequest(): List<WriteItem>? {
        val p = _progress.value
        val batch = p.current ?: return null
        if (p.inFlight) return null
        _progress.value = p.copy(inFlight = true)
        return batch
    }

    /**
     * [onResult] for a caller that only needs the write to finish: whatever the outcome, and even when settling
     * fails (the gallery could not be read back), it ends with a clean start for the next write.
     */
    suspend fun resolve(allowed: Boolean) {
        try {
            onResult(allowed)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            reset()
        }
    }

    /** Forgets everything, e.g. when the system request could not even be built. */
    fun reset() {
        _progress.value = WriteProgress()
    }

    /**
     * The user answered the system dialog. Returns how the write ended, or null when another request
     * is next (read it from [progress]).
     */
    suspend fun onResult(allowed: Boolean): WriteOutcome? {
        val current = _progress.value
        val batch = current.current ?: return null
        val write = current.write ?: return null
        if (!allowed) {
            reset()
            return WriteOutcome.Declined(current.applied, current.bytes)
        }

        val changed = settle(write, batch)

        val updated = current.copy(
            applied = current.applied + changed.size,
            remaining = current.remaining + (batch.size - changed.size),
            bytes = current.bytes + changed.sumOf { it.sizeBytes },
            index = current.index + 1,
            inFlight = false,
        )
        if (updated.index < updated.batches.size) {
            _progress.value = updated
            return null
        }
        reset()
        return if (updated.remaining == 0) {
            WriteOutcome.Done(updated.applied, updated.bytes)
        } else {
            WriteOutcome.Partly(updated.applied, updated.remaining, updated.bytes)
        }
    }
}
