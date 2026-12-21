// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.nonphoto

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.NonPhotoKind
import dev.photocleaner.domain.model.PreviousDecision
import dev.photocleaner.domain.model.nonPhotoCandidates
import dev.photocleaner.domain.model.pendingInOrder
import dev.photocleaner.domain.repository.MediaRepository
import dev.photocleaner.domain.repository.NonPhotoRepository
import dev.photocleaner.domain.util.launchCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** One picture the detector says is not a photograph. */
data class NonPhotoEntry(val item: MediaItem, val score: Double, val kind: NonPhotoKind)

sealed interface NonPhotoMessage {
    data class Trashed(val count: Int) : NonPhotoMessage

    data object Error : NonPhotoMessage
}

/** Where the screen is, one at a time. */
sealed interface NonPhotoPhase {
    data object Loading : NonPhotoPhase

    data object Failed : NonPhotoPhase

    /** Too few pictures have been analysed to list anything yet: [done] of the [target] that make the first list. */
    data class Analyzing(val done: Int, val target: Int) : NonPhotoPhase

    /** The list is shown; the rest may still be analysed in the background, see [NonPhotoUiState.progress]. */
    data object Ready : NonPhotoPhase
}

/** How far the analysis of the whole gallery has got: [done] of [total] pictures. */
data class AnalysisProgress(val done: Int, val total: Int)

data class NonPhotoUiState(
    val phase: NonPhotoPhase = NonPhotoPhase.Loading,
    /** Every picture found that is not in the trash. New findings join at the end, so the grid does not shift under the finger. */
    val entries: List<NonPhotoEntry> = emptyList(),
    /** Which kind is shown; null shows them all. */
    val filter: NonPhotoKind? = null,
    val selected: Set<Long> = emptySet(),
    val decisions: Map<Long, Decision> = emptyMap(),
    /** The analysis is still going on behind the list; null once everything has been analysed. */
    val progress: AnalysisProgress? = null,
    /** Some pictures could not be judged now (the text recognition was not available); they are tried again next time. */
    val incomplete: Boolean = false,
    val message: NonPhotoMessage? = null,
) {
    val visible: List<NonPhotoEntry> get() = if (filter == null) entries else entries.filter { it.kind == filter }

    /** How many of each kind, for the filter chips. */
    val counts: Map<NonPhotoKind, Int> get() = entries.groupingBy { it.kind }.eachCount()

    val allSelected: Boolean get() = visible.isNotEmpty() && visible.all { it.item.id in selected }
}

/**
 * "Not photos": memes, stickers, screenshots, documents and artwork found among the pictures nobody decided about yet.
 * The detector is an estimate, so it can be wrong in both directions; nothing is ticked for the trash until the user
 * ticks it, and a trashed picture can be restored.
 *
 * Reading the pictures takes minutes, so the list is shown as soon as [firstResultsAt] are analysed and the rest goes on
 * in the background while the screen is open. Each block is saved as it is done: leaving the screen stops the work, and
 * the next visit resumes from what was saved, with pictures added to the phone since going last ([pendingInOrder]).
 *
 * @param blockSize pictures analysed (and saved) between two updates of the screen.
 */
class NonPhotoViewModel(
    private val repository: MediaRepository,
    private val nonPhotos: NonPhotoRepository,
    writeScope: CoroutineScope? = null,
    private val firstResultsAt: Int = FIRST_RESULTS_AT,
    private val blockSize: Int = BLOCK,
) : ViewModel() {

    private val writeScope: CoroutineScope = writeScope ?: viewModelScope

    private val source = MutableStateFlow(NonPhotoSource(NonPhotoPhase.Loading))
    private val filter = MutableStateFlow<NonPhotoKind?>(null)
    private val ticked = MutableStateFlow<Set<Long>>(emptySet())
    private val message = MutableStateFlow<NonPhotoMessage?>(null)

    private var analysis: Job? = null
    private var lastBatch: List<PreviousDecision> = emptyList()

    val state: StateFlow<NonPhotoUiState> = combine(
        source,
        repository.observeDecisions(),
        filter,
        ticked,
        message,
    ) { load, decisions, kind, picked, msg ->
        // What went to the trash leaves the list.
        val entries = load.entries.filter { decisions[it.item.id] != Decision.TRASH }
        val visibleIds = entries.filter { kind == null || it.kind == kind }.map { it.item.id }.toSet()
        NonPhotoUiState(
            phase = load.phase,
            entries = entries,
            filter = kind,
            selected = picked.filterTo(HashSet()) { it in visibleIds },
            decisions = decisions,
            progress = load.progress,
            incomplete = load.incomplete,
            message = msg,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, NonPhotoUiState())

    init {
        load()
    }

    /** Lists what is already known and analyses the rest in the background, resuming from what was saved. */
    fun load() {
        analysis?.cancel()
        source.value = NonPhotoSource(NonPhotoPhase.Loading)
        analysis = viewModelScope.launchCatching(onError = { source.value = NonPhotoSource(NonPhotoPhase.Failed) }) {
            val items = repository.loadAll(MediaFilter.All)
            val decisions = repository.observeDecisions().first()
            val candidates = nonPhotoCandidates(items, decisions)
            val list = GrowingNonPhotoList(candidates, nonPhotos.cachedOf(candidates), firstResultsAt)

            source.value = list.snapshot(finished = list.queue.isEmpty())
            for (block in list.queue.chunked(blockSize)) {
                list.add(block, nonPhotos.analyze(block))
                source.value = list.snapshot(finished = false)
            }
            if (list.queue.isNotEmpty()) source.value = list.snapshot(finished = true)
        }
    }

    fun setFilter(kind: NonPhotoKind?) {
        filter.value = kind
    }

    fun toggle(id: Long) = ticked.update { if (id in it) it - id else it + id }

    /** The "select all" of the screen: ticks what is shown, or unticks it when it is all ticked already. */
    fun toggleAll() {
        val current = state.value
        val ids = current.visible.map { it.item.id }
        if (ids.isEmpty()) return
        ticked.update { if (current.allSelected) it - ids.toSet() else it + ids }
    }

    /** Sends the ticked pictures to the trash. */
    fun excludeSelected() {
        val current = state.value
        val items = current.entries.filter { it.item.id in current.selected }.map { it.item }
        if (items.isEmpty()) return
        writeScope.launchCatching(onError = { message.value = NonPhotoMessage.Error }) {
            lastBatch = repository.decideAll(items, Decision.TRASH)
            message.value = NonPhotoMessage.Trashed(items.size)
        }
    }

    /** Takes back the latest exclusion. */
    fun undoLast() {
        val batch = lastBatch
        if (batch.isEmpty()) return
        lastBatch = emptyList()
        message.value = null
        writeScope.launchCatching(onError = { message.value = NonPhotoMessage.Error }) { repository.restoreDecisions(batch) }
    }

    fun messageShown() {
        message.value = null
    }
}

/** The list is shown once this many pictures have been analysed. */
const val FIRST_RESULTS_AT = 500

/** Pictures read between two updates of the screen, and the unit that is kept if the user leaves midway. */
private const val BLOCK = 50
