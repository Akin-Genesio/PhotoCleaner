// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.reviewed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.PreviousDecision
import dev.photocleaner.domain.repository.MediaRepository
import dev.photocleaner.domain.util.launchCatching
import dev.photocleaner.domain.write.SelectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** One-off result shown to the user once and then cleared. */
sealed interface ReviewedMessage {
    /** [count] items went back to the review; the message offers to undo it. */
    data class Restored(val count: Int) : ReviewedMessage

    /** [count] items went to the trash; the message offers to undo it. */
    data class Trashed(val count: Int) : ReviewedMessage

    data object Error : ReviewedMessage
}

data class ReviewedUiState(
    val loading: Boolean = true,
    val error: Boolean = false,
    /** Everything marked as kept that is still in the gallery, newest first. */
    val items: List<MediaItem> = emptyList(),
    val selected: Set<Long> = emptySet(),
    val message: ReviewedMessage? = null,
) {
    val totalBytes: Long get() = items.sumOf { it.sizeBytes }
}

/**
 * The "reviewed items": a trash for what was kept with ✓. The user ticks items (or none, meaning all)
 * and either sends them back to the review ("restore", which forgets the decision) or to the trash
 * ("delete"). Both can be undone.
 *
 * Call [load] whenever the screen is shown, so it picks up what was kept in the meantime.
 *
 * @param writeScope where decisions are saved. It should outlive this ViewModel; defaults to the
 *   ViewModel's own scope for tests.
 */
class ReviewedViewModel(
    private val repository: MediaRepository,
    writeScope: CoroutineScope? = null,
) : ViewModel() {

    private val writeScope: CoroutineScope = writeScope ?: viewModelScope

    private val loaded = MutableStateFlow<List<MediaItem>?>(null)
    private val failed = MutableStateFlow(false)
    private val selection = SelectionState()
    private val message = MutableStateFlow<ReviewedMessage?>(null)

    /** What the latest restore or delete replaced, for [undoLast]. */
    private var lastBatch: List<PreviousDecision> = emptyList()

    val state: StateFlow<ReviewedUiState> = combine(
        loaded,
        failed,
        repository.observeDecisions(),
        selection.selected,
        message,
    ) { all, error, decisions, picked, msg ->
        val kept = all.orEmpty().filter { decisions[it.id] == Decision.KEEP }
        ReviewedUiState(
            loading = all == null && !error,
            error = error,
            items = kept,
            selected = SelectionState.within(picked, kept.mapTo(HashSet()) { it.id }),
            message = msg,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ReviewedUiState())

    fun load() {
        if (failed.value) {
            failed.value = false
            loaded.value = null
        }
        viewModelScope.launchCatching(onError = { failed.value = true }) {
            loaded.value = repository.loadAll(MediaFilter.All)
        }
    }

    fun toggle(id: Long) = selection.toggle(id)

    fun selectAll() = selection.selectAll(state.value.items.map { it.id })

    fun clearSelection() = selection.clear()

    /** Sends the ticked items (all of them when none is ticked) back to the review. */
    fun restore() = apply { items ->
        repository.restoreDecisions(items.map { PreviousDecision(it, null) })
        ReviewedMessage.Restored(items.size)
    }

    /** Sends the ticked items (all of them when none is ticked) to the trash. */
    fun trash() = apply { items ->
        repository.decideAll(items, Decision.TRASH)
        ReviewedMessage.Trashed(items.size)
    }

    /** Takes back the latest restore or delete: the items are kept again. */
    fun undoLast() {
        val batch = lastBatch
        if (batch.isEmpty()) return
        lastBatch = emptyList()
        message.value = null
        writeScope.launchCatching(onError = { message.value = ReviewedMessage.Error }) {
            repository.restoreDecisions(batch)
        }
    }

    fun messageShown() {
        message.value = null
    }

    private fun apply(action: suspend (List<MediaItem>) -> ReviewedMessage) {
        val current = state.value
        val items = if (current.selected.isEmpty()) current.items else current.items.filter { it.id in current.selected }
        if (items.isEmpty()) return
        selection.clear()
        writeScope.launchCatching(onError = { message.value = ReviewedMessage.Error }) {
            // Every item here is kept, so undoing means making each one kept again.
            lastBatch = items.map { PreviousDecision(it, Decision.KEEP) }
            message.value = action(items)
        }
    }
}
