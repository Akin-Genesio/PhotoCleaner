package dev.photocleaner.feature.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.MonthSection
import dev.photocleaner.domain.model.PreviousDecision
import dev.photocleaner.domain.model.sectionsByMonth
import dev.photocleaner.domain.model.onlyFavorites
import dev.photocleaner.domain.model.shownInGallery
import dev.photocleaner.domain.repository.DEFAULT_GRID_COLUMNS
import dev.photocleaner.domain.repository.AlbumRepository
import dev.photocleaner.domain.repository.FavoriteRepository
import dev.photocleaner.domain.repository.GallerySettings
import dev.photocleaner.domain.repository.MediaRepository
import dev.photocleaner.domain.repository.NoAlbumRepository
import dev.photocleaner.domain.repository.NoFavorites
import dev.photocleaner.domain.util.launchCatching
import dev.photocleaner.domain.write.SelectionState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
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
    private val favoriteRepository: FavoriteRepository = NoFavorites,
    private val albumRepository: AlbumRepository = NoAlbumRepository,
) : ViewModel() {

    /** The album this grid shows, when the choice is an album; its extra actions (take out, cover, rename) apply to it. */
    val albumName: String? = (filter as? MediaFilter.InAlbum)?.name

    private val writeScope: CoroutineScope = writeScope ?: viewModelScope

    /** The ids marked as favourites, for the hearts on the cells. */
    val favorites: StateFlow<Set<Long>> get() = favoriteRepository.favorites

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

    /** The items the latest "send to trash" also took out of the album, so undoing can put them back. */
    private var lastLeftAlbum: List<MediaItem> = emptyList()

    private val shown: Flow<GalleryUiState> = combine(
        loaded,
        repository.observeDecisions(),
        selection.selected,
        message,
        columns,
    ) { load, decisions, picked, msg, cols ->
        val kept = decisions.values.count { it == Decision.KEEP }
        val trashed = decisions.values.count { it == Decision.TRASH }
        when (load) {
            Loaded.Loading -> GalleryUiState(loading = true, decisions = decisions, kept = kept, trashed = trashed, columns = cols, message = msg)
            Loaded.Failed -> GalleryUiState(loading = false, error = true, decisions = decisions, kept = kept, trashed = trashed, columns = cols, message = msg)
            is Loaded.Ready -> GalleryUiState(
                loading = false,
                items = load.items.shownInGallery(decisions),
                sections = load.sections.shownInGallery(decisions),
                decisions = decisions,
                // An item that left the gallery, or went to the trash, cannot stay selected.
                selected = SelectionState.within(picked, load.ids).filterTo(HashSet()) { decisions[it] != Decision.TRASH },
                kept = kept,
                trashed = trashed,
                columns = cols,
                message = msg,
            )
        }
    }

    val state: StateFlow<GalleryUiState> = combine(shown, favoriteRepository.favorites, albumRepository.albums) { s, marked, records ->
        // The Favoritas grid and an album's grid follow their members live: an item taken out of them leaves, like one
        // sent to the trash.
        val members = when (filter) {
            MediaFilter.Favorites -> marked
            is MediaFilter.InAlbum -> records.firstOrNull { it.name.equals(filter.name, ignoreCase = true) }?.members.orEmpty()
            else -> null
        }
        if (members != null) {
            s.copy(
                items = s.items.onlyFavorites(members),
                sections = s.sections.onlyFavorites(members),
                selected = s.selected.filterTo(HashSet()) { it in members },
            )
        } else {
            s
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, GalleryUiState())

    fun load() {
        // Keep showing the grid while it reloads, except after an error, where a spinner is clearer.
        if (loaded.value is Loaded.Failed) loaded.value = Loaded.Loading
        viewModelScope.launchCatching(onError = { loaded.value = Loaded.Failed }) {
            val items = repository.loadAll(filter)
            val sections = withContext(computation) { sectionsByMonth(items, zone()) }
            loaded.value = Loaded.Ready(items, sections)
        }
    }

    fun toggle(id: Long) = selection.toggle(id)

    /** Zooms the grid to [count] columns (kept within the allowed range) and remembers it. */
    fun setColumns(count: Int) {
        settings.columns = count // the setting brings it inside the allowed range
        columns.value = settings.columns
    }

    /** Ticks everything the grid shows (not what is in the trash). */
    fun selectAll() {
        selection.selectAll(state.value.items.map { it.id })
    }

    fun clearSelection() = selection.clear()

    fun trashSelected() = decideSelected(Decision.TRASH)

    /** Takes the selection out of this album. The files are untouched, and the items stay in the gallery. */
    fun removeSelectedFromAlbum() {
        val album = albumName ?: return
        val items = selectedItems()
        if (items.isEmpty()) return
        selection.clear()
        writeScope.launchCatching(onError = { message.value = GalleryMessage.Error }) { albumRepository.remove(album, items) }
    }

    /** Makes the one selected item the cover of this album. */
    fun setCoverOfSelected() {
        val album = albumName ?: return
        val item = selectedItems().singleOrNull() ?: return
        selection.clear()
        writeScope.launchCatching(onError = { message.value = GalleryMessage.Error }) { albumRepository.setCover(album, item.id) }
    }

    /** Gives this album a new name; its items and cover stay. */
    fun renameAlbum(newName: String) {
        val album = albumName ?: return
        writeScope.launchCatching(onError = { message.value = GalleryMessage.Error }) { albumRepository.rename(album, newName) }
    }

    /** Ends this album. Its items are untouched, only the list goes. */
    fun deleteAlbum() {
        val album = albumName ?: return
        writeScope.launchCatching(onError = { message.value = GalleryMessage.Error }) { albumRepository.delete(album) }
    }

    /** The ticked items, in grid order. */
    fun selectedItems(): List<MediaItem> {
        val picked = selection.selected.value
        return state.value.items.filter { it.id in picked }
    }

    /** The heart of the selection: takes them all out of the favourites when they all are one, otherwise adds them. */
    fun favoriteSelected() {
        val ready = loaded.value as? Loaded.Ready ?: return
        val picked = selection.selected.value
        val items = ready.items.filter { it.id in picked }
        if (items.isEmpty()) return
        val marked = favoriteRepository.favorites.value
        favoriteRepository.set(items, favorite = !items.all { it.id in marked })
        selection.clear()
    }

    fun keepSelected() = decideSelected(Decision.KEEP)

    /** Takes back the latest "send to trash" or "keep", restoring what each item had before. */
    fun undoLast() {
        val batch = lastBatch
        if (batch.isEmpty()) return
        lastBatch = emptyList()
        val leftAlbum = lastLeftAlbum
        lastLeftAlbum = emptyList()
        message.value = null
        writeScope.launchCatching(onError = { message.value = GalleryMessage.Error }) {
            repository.restoreDecisions(batch)
            // Sending to the trash from an album also took the items out of it: undoing puts them back.
            albumName?.let { albumRepository.add(it, leftAlbum) }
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
        writeScope.launchCatching(onError = { message.value = GalleryMessage.Error }) {
            lastBatch = repository.decideAll(items, decision)
            lastLeftAlbum = emptyList()
            if (decision == Decision.TRASH && albumName != null) {
                // In an album, sending to the trash also takes the items out of the album.
                albumRepository.remove(albumName, items)
                lastLeftAlbum = items
            }
            message.value = if (decision == Decision.TRASH) GalleryMessage.Trashed(items.size) else GalleryMessage.Kept(items.size)
        }
    }
}
