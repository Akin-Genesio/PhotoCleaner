// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.similar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.PerceptualHash
import dev.photocleaner.domain.model.PreviousDecision
import dev.photocleaner.domain.model.SimilarKind
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.findSimilarByHash
import dev.photocleaner.domain.model.generalCandidates
import dev.photocleaner.domain.model.SimilarGroup
import dev.photocleaner.domain.model.YearBlock
import dev.photocleaner.domain.model.bestOf
import dev.photocleaner.domain.model.findSimilarGroups
import dev.photocleaner.domain.model.groupsByDay
import dev.photocleaner.domain.model.markableInGroup
import dev.photocleaner.domain.repository.FavoriteRepository
import dev.photocleaner.domain.repository.MediaRepository
import dev.photocleaner.domain.repository.NoFavorites
import dev.photocleaner.domain.repository.PhotoAnalysisRepository
import dev.photocleaner.domain.util.launchCatching
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.time.ZoneId

/** One-off result shown to the user once and then cleared. */
sealed interface SimilarMessage {
    /** [count] photos went to the trash; the message offers to undo it. */
    data class Trashed(val count: Int) : SimilarMessage

    data object Error : SimilarMessage
}

/** Where the screen is: one at a time, so it never has to guess from several flags. */
sealed interface SimilarPhase {
    data object Loading : SimilarPhase

    data object Failed : SimilarPhase

    /**
     * General kind: the photos are analysed before they can be compared, [done] of [total] so far. [started] is
     * false until the user accepts the wait; then the screen shows the warning and nothing runs until
     * [SimilarViewModel.startAnalysis].
     */
    data class Hashing(val done: Int, val total: Int, val started: Boolean) : SimilarPhase

    /** The groups can be listed. */
    data object Ready : SimilarPhase
}

data class SimilarUiState(
    val phase: SimilarPhase = SimilarPhase.Loading,
    /** Bursts under their year, month and day, newest first. Photos in the trash are not shown. */
    val years: List<YearBlock> = emptyList(),
    val decisions: Map<Long, Decision> = emptyMap(),
    /** The best shot of each burst already analysed, by the burst's key. Bursts not yet analysed have none. */
    val best: Map<Long, Long> = emptyMap(),
    /** Photos ticked for the trash. Nothing starts ticked: the user ticks photos, or a whole burst with [SimilarViewModel.toggleGroup]. */
    val selected: Set<Long> = emptySet(),
    /**
     * For each group (by key) the photos its "Selecionar" ticks: all but the best (not the kept ones). A group
     * whose best photo is not known yet, or that has nothing to tick, is absent.
     */
    val markable: Map<Long, Set<Long>> = emptyMap(),
    /** The size of the ticked photos, in bytes: what deleting them frees. */
    val selectedBytes: Long = 0,
    /** How many bursts have been analysed so far, out of [totalGroups]. */
    val analyzed: Int = 0,
    val totalGroups: Int = 0,
    val analysisFailed: Boolean = false,
    val message: SimilarMessage? = null,
) {
    /** True while the sharpness of the bursts is still being worked out (camera kind). */
    val analyzing: Boolean get() = phase == SimilarPhase.Ready && !analysisFailed && analyzed < totalGroups

    /** What the screen's "select all" ticks: the photos every group's own "Selecionar" would tick. */
    val allMarkable: Set<Long> get() = markable.values.flatMapTo(HashSet()) { it }

    val groups: List<SimilarGroup> get() = years.flatMap { y -> y.months.flatMap { m -> m.days.flatMap { it.groups } } }
}

/**
 * "Similar photos". The [SimilarKind.Camera] kind lists bursts of shots a few seconds apart; the
 * [SimilarKind.General] kind lists the other photos that look alike, which first have to be analysed (about a
 * minute and a half for ten thousand photos the first time, remembered afterwards) and only after the user
 * accepted the wait ([startAnalysis]). The best photo of each group is marked: by sharpness, worked out in the
 * background newest group first, for bursts; by resolution and size for lookalikes. Nothing is ticked for the
 * trash until the user ticks photos, or presses "Selecionar" on a group to tick all but its best.
 *
 * @param writeScope where decisions are saved. It should outlive this ViewModel; defaults to the
 *   ViewModel's own scope for tests.
 * @param computation where grouping thousands of photos runs.
 */
class SimilarViewModel(
    private val repository: MediaRepository,
    private val photos: PhotoAnalysisRepository,
    private val kind: SimilarKind,
    writeScope: CoroutineScope? = null,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
    private val favoriteRepository: FavoriteRepository = NoFavorites,
) : ViewModel() {

    private val writeScope: CoroutineScope = writeScope ?: viewModelScope

    /** The ids marked as favourites, for the heart on each photo. */
    val favorites: StateFlow<Set<Long>> get() = favoriteRepository.favorites

    /** The phase, with the groups found once it is [SimilarPhase.Ready]. */
    private class Source(val phase: SimilarPhase, val groups: List<SimilarGroup> = emptyList())

    /** What the general kind works from, kept while the photos are being analysed. */
    private class GeneralWork(val items: List<MediaItem>, val decisions: Map<Long, Decision>, val candidates: List<MediaItem>)

    /** Sharpness found so far, and which photos have been looked at (a photo that cannot be read is looked at but has no score). */
    private data class Analysis(
        val scores: Map<Long, Double> = emptyMap(),
        val looked: Set<Long> = emptySet(),
        val failed: Boolean = false,
    )

    private val source = MutableStateFlow(Source(SimilarPhase.Loading))
    private val analysis = MutableStateFlow(Analysis())
    private val ticked = MutableStateFlow<Set<Long>>(emptySet())
    private val message = MutableStateFlow<SimilarMessage?>(null)

    private var lastBatch: List<PreviousDecision> = emptyList()
    private var scoring: Job? = null
    private var hashing: Job? = null
    private var pending: GeneralWork? = null

    val state: StateFlow<SimilarUiState> = combine(
        source,
        repository.observeDecisions(),
        analysis,
        ticked,
        message,
    ) { load, decisions, found, picked, msg ->
        if (load.phase == SimilarPhase.Ready) {
            ready(load.groups, decisions, found, picked, msg)
        } else {
            SimilarUiState(phase = load.phase, decisions = decisions, message = msg)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SimilarUiState())

    init {
        load()
    }

    fun load() {
        if (source.value.phase == SimilarPhase.Failed) source.value = Source(SimilarPhase.Loading)
        scoring?.cancel()
        hashing?.cancel()
        viewModelScope.launchCatching(onError = { source.value = Source(SimilarPhase.Failed) }) {
            val items = repository.loadAll(MediaFilter.All)
            val decisions = repository.observeDecisions().first()
            when (kind) {
                SimilarKind.Camera -> {
                    // The bursts are fixed now: trashing a photo later shrinks its burst instead of re-chaining the rest.
                    val groups = withContext(computation) { findSimilarGroups(items, decisions) }
                    source.value = Source(SimilarPhase.Ready, groups)
                    analyze(groups)
                }
                SimilarKind.General -> {
                    val candidates = generalCandidates(items, decisions)
                    val work = GeneralWork(items, decisions, candidates)
                    val known = photos.cachedHashesOf(candidates)
                    if (known.size >= candidates.size) {
                        showGeneral(work, known)
                    } else {
                        // Not everything has been analysed: wait for the user to accept the delay.
                        pending = work
                        source.value = Source(SimilarPhase.Hashing(known.size, candidates.size, started = false))
                    }
                }
            }
        }
    }

    /**
     * General kind: the user accepted the wait. Analyses the photos not analysed yet, a block at a time, and
     * then lists the groups. Leaving the screen stops it, keeping what was done, so the next visit resumes.
     */
    fun startAnalysis() {
        val work = pending ?: return
        pending = null
        hashing?.cancel()
        hashing = viewModelScope.launchCatching(onError = { source.value = Source(SimilarPhase.Failed) }) {
            val hashes = HashMap<Long, PerceptualHash>(photos.cachedHashesOf(work.candidates))
            source.value = Source(SimilarPhase.Hashing(hashes.size, work.candidates.size, started = true))
            for (block in work.candidates.filter { it.id !in hashes }.chunked(HASH_BLOCK)) {
                hashes.putAll(photos.hashesOf(block))
                source.value = Source(SimilarPhase.Hashing(hashes.size, work.candidates.size, started = true))
            }
            showGeneral(work, hashes)
        }
    }

    private suspend fun showGeneral(work: GeneralWork, hashes: Map<Long, PerceptualHash>) {
        val groups = withContext(computation) { findSimilarByHash(work.items, hashes, work.decisions) }
        // Nothing more to analyse: the best of a general group goes by resolution and size, see [ready].
        source.value = Source(SimilarPhase.Ready, groups)
    }

    /** The heart of one photo: adds it to the favourites, or takes it out when it already is one. */
    fun toggleFavorite(id: Long) {
        val item = state.value.groups.flatMap { it.items }.firstOrNull { it.id == id } ?: return
        favoriteRepository.toggle(listOf(item))
    }

    fun toggle(id: Long) = ticked.update { if (id in it) it - id else it + id }

    /** The "select all" of the screen: ticks [SimilarUiState.allMarkable], or unticks them when they are all ticked already. */
    fun toggleAll() = tick(state.value.allMarkable)

    /**
     * The "Selecionar" of a burst: ticks the photos in [SimilarUiState.markable] for it (all but the best, not the
     * kept ones), or unticks them when they are all ticked already. Does nothing until the burst has been
     * analysed, since only then is there a best photo to leave out.
     */
    fun toggleGroup(key: Long) = tick(state.value.markable[key].orEmpty())

    private fun tick(ids: Set<Long>) {
        if (ids.isEmpty()) return
        ticked.update { if (it.containsAll(ids)) it - ids else it + ids }
    }

    /** Sends the ticked photos of one burst to the trash. */
    fun excludeGroup(key: Long) {
        val current = state.value
        val group = current.groups.firstOrNull { it.key == key } ?: return
        trash(group.items.filter { it.id in current.selected }.map { it.id })
    }

    /**
     * Settles a burst with one tap: its best photo is kept and the others go to the trash. Does nothing until the burst has
     * been analysed, since only then is there a best photo. Undo puts every photo back as it was.
     */
    fun keepBest(key: Long) {
        val current = state.value
        val group = current.groups.firstOrNull { it.key == key } ?: return
        val best = group.items.firstOrNull { it.id == current.best[key] } ?: return
        val others = group.items.filter { it.id != best.id }
        if (others.isEmpty()) return
        writeScope.launchCatching(onError = { message.value = SimilarMessage.Error }) {
            val keptBefore = repository.decideAll(listOf(best), Decision.KEEP)
            val trashedBefore = repository.decideAll(others, Decision.TRASH)
            lastBatch = keptBefore + trashedBefore
            message.value = SimilarMessage.Trashed(others.size)
        }
    }

    /** Sends every ticked photo, in all bursts, to the trash. */
    fun excludeSelected() {
        val current = state.value
        trash(current.groups.flatMap { it.items }.filter { it.id in current.selected }.map { it.id })
    }

    /** Takes back the latest exclusion, restoring what each photo had before. */
    fun undoLast() {
        val batch = lastBatch
        if (batch.isEmpty()) return
        lastBatch = emptyList()
        message.value = null
        writeScope.launchCatching(onError = { message.value = SimilarMessage.Error }) {
            repository.restoreDecisions(batch)
        }
    }

    fun messageShown() {
        message.value = null
    }

    private fun trash(ids: List<Long>) {
        if (ids.isEmpty()) return
        val wanted = ids.toHashSet()
        val items = state.value.groups.flatMap { it.items }.filter { it.id in wanted }
        writeScope.launchCatching(onError = { message.value = SimilarMessage.Error }) {
            lastBatch = repository.decideAll(items, Decision.TRASH)
            message.value = SimilarMessage.Trashed(items.size)
        }
    }

    private fun analyze(groups: List<SimilarGroup>) {
        analysis.value = Analysis()
        scoring = viewModelScope.launchCatching(onError = { analysis.update { it.copy(failed = true) } }) {
            for (group in groups) {
                val scores = photos.scoresOf(group.items)
                analysis.update { it.copy(scores = it.scores + scores, looked = it.looked + group.items.map { item -> item.id }) }
            }
        }
    }

    private fun ready(
        all: List<SimilarGroup>,
        decisions: Map<Long, Decision>,
        found: Analysis,
        picked: Set<Long>,
        msg: SimilarMessage?,
    ): SimilarUiState {
        // What went to the trash leaves its burst; a burst left with one photo is gone.
        val remaining = all.mapNotNull { group ->
            val items = group.items.filter { decisions[it.id] != Decision.TRASH }
            if (items.size >= 2) SimilarGroup(items, group.key) else null
        }
        val best = HashMap<Long, Long>()
        val selected = HashSet<Long>()
        var selectedBytes = 0L
        val markable = HashMap<Long, Set<Long>>()
        for (group in remaining) {
            kind.bestOf(group, found.scores, found.looked)?.let { top ->
                best[group.key] = top.id
                markableInGroup(group, top, decisions).takeIf { it.isNotEmpty() }?.let { markable[group.key] = it }
            }
            for (item in group.items) {
                if (item.id in picked) {
                    selected += item.id
                    selectedBytes += item.sizeBytes
                }
            }
        }
        return SimilarUiState(
            phase = SimilarPhase.Ready,
            years = groupsByDay(remaining, zone()),
            decisions = decisions,
            best = best,
            markable = markable,
            selected = selected,
            selectedBytes = selectedBytes,
            analyzed = all.count { kind.bestOf(it, found.scores, found.looked) != null },
            totalGroups = all.size,
            analysisFailed = found.failed,
            message = msg,
        )
    }
}

/** Photos analysed between two updates of the progress, and the unit that is kept if the user leaves midway. */
private const val HASH_BLOCK = 200
