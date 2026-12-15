package dev.photocleaner.feature.nonphoto

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.NonPhotoKind
import dev.photocleaner.domain.model.NonPhotoResult
import dev.photocleaner.domain.model.PreviousDecision
import dev.photocleaner.domain.model.nonPhotoCandidates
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

    /** The pictures are read before they can be listed: [done] of [total]. Nothing runs until the user accepts ([started]). */
    data class Analyzing(val done: Int, val total: Int, val started: Boolean) : NonPhotoPhase

    data object Ready : NonPhotoPhase
}

data class NonPhotoUiState(
    val phase: NonPhotoPhase = NonPhotoPhase.Loading,
    /** Every picture found that is not in the trash, most "drawn" first. */
    val entries: List<NonPhotoEntry> = emptyList(),
    /** Which kind is shown; null shows them all. */
    val filter: NonPhotoKind? = null,
    val selected: Set<Long> = emptySet(),
    val decisions: Map<Long, Decision> = emptyMap(),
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
 * ticks it, and a trashed picture can be restored. The first time the pictures have to be read, which takes minutes and
 * starts only after the user accepts the wait ([startAnalysis]); afterwards the verdicts are remembered.
 */
class NonPhotoViewModel(
    private val repository: MediaRepository,
    private val nonPhotos: NonPhotoRepository,
    writeScope: CoroutineScope? = null,
) : ViewModel() {

    private val writeScope: CoroutineScope = writeScope ?: viewModelScope

    private class Source(val phase: NonPhotoPhase, val entries: List<NonPhotoEntry> = emptyList(), val incomplete: Boolean = false)

    /** What the analysis works from while it waits for the user's go-ahead. */
    private class Work(val candidates: List<MediaItem>, val known: Map<Long, NonPhotoResult>)

    private val source = MutableStateFlow(Source(NonPhotoPhase.Loading))
    private val filter = MutableStateFlow<NonPhotoKind?>(null)
    private val ticked = MutableStateFlow<Set<Long>>(emptySet())
    private val message = MutableStateFlow<NonPhotoMessage?>(null)

    private var pending: Work? = null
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
            incomplete = load.incomplete,
            message = msg,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, NonPhotoUiState())

    init {
        load()
    }

    fun load() {
        analysis?.cancel()
        source.value = Source(NonPhotoPhase.Loading)
        viewModelScope.launchCatching(onError = { source.value = Source(NonPhotoPhase.Failed) }) {
            val items = repository.loadAll(MediaFilter.All)
            val decisions = repository.observeDecisions().first()
            val candidates = nonPhotoCandidates(items, decisions)
            val known = nonPhotos.cachedOf(candidates)
            if (known.size >= candidates.size) {
                show(candidates, known, incomplete = false)
            } else {
                pending = Work(candidates, known)
                source.value = Source(NonPhotoPhase.Analyzing(known.size, candidates.size, started = false))
            }
        }
    }

    /** The user accepted the wait: reads what is not remembered yet, a block at a time. Leaving the screen stops it, keeping what was done. */
    fun startAnalysis() {
        val work = pending ?: return
        pending = null
        analysis?.cancel()
        analysis = viewModelScope.launchCatching(onError = { source.value = Source(NonPhotoPhase.Failed) }) {
            val results = HashMap(work.known)
            var skipped = 0
            source.value = Source(NonPhotoPhase.Analyzing(results.size, work.candidates.size, started = true))
            for (block in work.candidates.filter { it.id !in results }.chunked(BLOCK)) {
                val found = nonPhotos.analyze(block)
                results.putAll(found)
                skipped += block.count { it.id !in found }
                source.value = Source(NonPhotoPhase.Analyzing(results.size + skipped, work.candidates.size, started = true))
            }
            show(work.candidates, results, incomplete = skipped > 0)
        }
    }

    private fun show(candidates: List<MediaItem>, results: Map<Long, NonPhotoResult>, incomplete: Boolean) {
        val entries = candidates.mapNotNull { item ->
            val result = results[item.id] ?: return@mapNotNull null
            result.kind?.let { NonPhotoEntry(item, result.score, it) }
        }.sortedByDescending { it.score }
        source.value = Source(NonPhotoPhase.Ready, entries, incomplete)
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

/** Pictures read between two updates of the progress, and the unit that is kept if the user leaves midway. */
private const val BLOCK = 100
