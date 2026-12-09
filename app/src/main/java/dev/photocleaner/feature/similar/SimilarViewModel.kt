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
import dev.photocleaner.domain.model.isGeneralCandidate
import dev.photocleaner.domain.model.SimilarGroup
import dev.photocleaner.domain.model.YearBlock
import dev.photocleaner.domain.model.bestOf
import dev.photocleaner.domain.model.findSimilarGroups
import dev.photocleaner.domain.model.groupsByDay
import dev.photocleaner.domain.model.markableInGroup
import dev.photocleaner.domain.repository.MediaRepository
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

data class SimilarUiState(
    val loading: Boolean = true,
    val error: Boolean = false,
    /** Bursts under their year, month and day, newest first. Photos in the trash are not shown. */
    val years: List<YearBlock> = emptyList(),
    val decisions: Map<Long, Decision> = emptyMap(),
    /** The best shot of each burst already analysed, by the burst's key. Bursts not yet analysed have none. */
    val best: Map<Long, Long> = emptyMap(),
    /** Photos ticked for the trash. Nothing starts ticked: the user ticks photos, or a whole burst with [SimilarViewModel.toggleGroup]. */
    val selected: Set<Long> = emptySet(),
    /** What "select all" ticks: in every group whose best photo is known, every photo but the best (not the kept ones). */
    val markable: Set<Long> = emptySet(),
    /** How many bursts have been analysed so far, out of [totalGroups]. */
    val analyzed: Int = 0,
    val totalGroups: Int = 0,
    val analysisFailed: Boolean = false,
    val message: SimilarMessage? = null,
    /**
     * General kind only: the photos have to be analysed before they can be compared, and the user has not yet
     * accepted the wait. While true the screen shows the warning, and nothing runs until [SimilarViewModel.startAnalysis].
     */
    val awaitingConsent: Boolean = false,
    /** General kind only: photos analysed so far out of [hashTotal], while the comparison is being prepared. */
    val hashDone: Int = 0,
    val hashTotal: Int = 0,
) {
    /** True while the photos' looks are being worked out (General kind, after the user accepted the wait). */
    val hashing: Boolean get() = loading && !awaitingConsent && hashTotal > 0

    val analyzing: Boolean get() = !loading && !error && !analysisFailed && analyzed < totalGroups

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
) : ViewModel() {

    private val writeScope: CoroutineScope = writeScope ?: viewModelScope

    private sealed interface Loaded {
        data object Loading : Loaded
        data object Failed : Loaded
        class Ready(val groups: List<SimilarGroup>) : Loaded

        /** General kind: [done] of [total] photos analysed; [started] is false until the user accepts the wait. */
        class Hashing(val done: Int, val total: Int, val started: Boolean) : Loaded
    }

    /** What the general kind works from, kept while the photos are being analysed. */
    private class GeneralWork(val items: List<MediaItem>, val decisions: Map<Long, Decision>, val candidates: List<MediaItem>)

    /** Sharpness found so far, and which photos have been looked at (a photo that cannot be read is looked at but has no score). */
    private data class Analysis(
        val scores: Map<Long, Double> = emptyMap(),
        val looked: Set<Long> = emptySet(),
        val failed: Boolean = false,
    )

    private val loaded = MutableStateFlow<Loaded>(Loaded.Loading)
    private val analysis = MutableStateFlow(Analysis())
    private val ticked = MutableStateFlow<Set<Long>>(emptySet())
    private val message = MutableStateFlow<SimilarMessage?>(null)

    private var lastBatch: List<PreviousDecision> = emptyList()
    private var scoring: Job? = null
    private var hashing: Job? = null
    private var pending: GeneralWork? = null

    val state: StateFlow<SimilarUiState> = combine(
        loaded,
        repository.observeDecisions(),
        analysis,
        ticked,
        message,
    ) { load, decisions, found, picked, msg ->
        when (load) {
            Loaded.Loading -> SimilarUiState(loading = true, decisions = decisions, message = msg)
            Loaded.Failed -> SimilarUiState(loading = false, error = true, decisions = decisions, message = msg)
            is Loaded.Hashing -> SimilarUiState(
                loading = true,
                decisions = decisions,
                message = msg,
                awaitingConsent = !load.started,
                hashDone = load.done,
                hashTotal = load.total,
            )
            is Loaded.Ready -> ready(load.groups, decisions, found, picked, msg)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SimilarUiState())

    init {
        load()
    }

    fun load() {
        if (loaded.value is Loaded.Failed) loaded.value = Loaded.Loading
        scoring?.cancel()
        hashing?.cancel()
        viewModelScope.launchCatching(onError = { loaded.value = Loaded.Failed }) {
            val items = repository.loadAll(MediaFilter.All)
            val decisions = repository.observeDecisions().first()
            when (kind) {
                SimilarKind.Camera -> {
                    // The bursts are fixed now: trashing a photo later shrinks its burst instead of re-chaining the rest.
                    val groups = withContext(computation) { findSimilarGroups(items, decisions) }
                    loaded.value = Loaded.Ready(groups)
                    analyze(groups)
                }
                SimilarKind.General -> {
                    val candidates = items.filter { isGeneralCandidate(it) && decisions[it.id] != Decision.TRASH }
                    val work = GeneralWork(items, decisions, candidates)
                    val known = photos.cachedHashesOf(candidates)
                    if (known.size >= candidates.size) {
                        showGeneral(work, known)
                    } else {
                        // Not everything has been analysed: wait for the user to accept the delay.
                        pending = work
                        loaded.value = Loaded.Hashing(known.size, candidates.size, started = false)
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
        hashing = viewModelScope.launchCatching(onError = { loaded.value = Loaded.Failed }) {
            val hashes = HashMap<Long, PerceptualHash>(photos.cachedHashesOf(work.candidates))
            loaded.value = Loaded.Hashing(hashes.size, work.candidates.size, started = true)
            for (block in work.candidates.filter { it.id !in hashes }.chunked(HASH_BLOCK)) {
                hashes.putAll(photos.hashesOf(block))
                loaded.value = Loaded.Hashing(hashes.size, work.candidates.size, started = true)
            }
            showGeneral(work, hashes)
        }
    }

    private suspend fun showGeneral(work: GeneralWork, hashes: Map<Long, PerceptualHash>) {
        val groups = withContext(computation) { findSimilarByHash(work.items, hashes, work.decisions) }
        // Nothing more to analyse: the best of a general group goes by resolution and size, see [ready].
        loaded.value = Loaded.Ready(groups)
    }

    fun toggle(id: Long) = ticked.update { if (id in it) it - id else it + id }

    /**
     * The "select all" of the screen: ticks [SimilarUiState.markable], the photos every group's own "Selecionar"
     * would tick, or unticks them when they are all ticked already.
     */
    fun toggleAll() {
        val markable = state.value.markable
        if (markable.isEmpty()) return
        ticked.update { if (it.containsAll(markable)) it - markable else it + markable }
    }

    /**
     * The "Selecionar" of a burst: ticks every photo but the best one (not the ones already kept), or
     * unticks them when they are all ticked already. Does nothing until the burst has been analysed,
     * since only then is there a best photo to leave out.
     */
    fun toggleGroup(key: Long) {
        val current = state.value
        val group = current.groups.firstOrNull { it.key == key } ?: return
        val bestId = current.best[key] ?: return
        val markable = markableInGroup(group, group.items.first { it.id == bestId }, current.decisions)
        if (markable.isEmpty()) return
        ticked.update { if (it.containsAll(markable)) it - markable else it + markable }
    }

    /** Sends the ticked photos of one burst to the trash. */
    fun excludeGroup(key: Long) {
        val current = state.value
        val group = current.groups.firstOrNull { it.key == key } ?: return
        trash(group.items.filter { it.id in current.selected }.map { it.id })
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
            if (items.size >= 2) SimilarGroup(items) else null
        }
        val best = HashMap<Long, Long>()
        val selected = HashSet<Long>()
        val markable = HashSet<Long>()
        // Sharpness tells apart the shots of a burst, but not copies of one picture: recompression noise
        // makes a worse copy look sharper. Between lookalikes the copy with more pixels and bytes is the best.
        val scores = if (kind == SimilarKind.Camera) found.scores else emptyMap()
        for (group in remaining) {
            // A burst's best photo is only known once every photo of it has been scored.
            if (kind == SimilarKind.General || group.items.all { it.id in found.looked }) {
                val top = bestOf(group.items, scores)
                best[group.key] = top.id
                markable += markableInGroup(group, top, decisions)
            }
            for (item in group.items) if (item.id in picked) selected += item.id
        }
        return SimilarUiState(
            loading = false,
            years = groupsByDay(remaining, zone()),
            decisions = decisions,
            best = best,
            markable = markable,
            selected = selected,
            analyzed = if (kind == SimilarKind.Camera) all.count { g -> g.items.all { it.id in found.looked } } else all.size,
            totalGroups = all.size,
            analysisFailed = found.failed,
            message = msg,
        )
    }
}

/** Photos analysed between two updates of the progress, and the unit that is kept if the user leaves midway. */
private const val HASH_BLOCK = 200
