package dev.photocleaner.feature.albums

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.model.AlbumNameProblem
import dev.photocleaner.domain.model.AlbumSummary
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.albumsOf
import dev.photocleaner.domain.repository.MediaRepository
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.albumNameProblem
import dev.photocleaner.domain.repository.AlbumRepository
import dev.photocleaner.domain.util.launchCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

data class AlbumsUiState(
    val loading: Boolean = true,
    /** The albums that exist now, by name. */
    val albums: List<AlbumSummary> = emptyList(),
)

/**
 * The albums as the sheet that adds to one, and the dialog that renames one, need them: the list that exists, and
 * whether a typed name is usable.
 *
 * @param writeScope where the albums are changed. It should outlive this ViewModel, which goes away with the sheet;
 *   defaults to the ViewModel's own scope for tests.
 */
class AlbumsViewModel(
    private val albums: AlbumRepository,
    private val media: MediaRepository,
    writeScope: CoroutineScope? = null,
) : ViewModel() {

    private val writeScope: CoroutineScope = writeScope ?: viewModelScope

    private val _state = MutableStateFlow(AlbumsUiState())
    val state: StateFlow<AlbumsUiState> = _state.asStateFlow()

    /** Reads the albums that exist, with their covers; call it when the sheet or dialog opens. */
    fun load() {
        viewModelScope.launchCatching(onError = { _state.value = AlbumsUiState(loading = false) }) {
            albums.refresh()
            val items = media.loadAll(MediaFilter.All)
            val decisions = media.observeDecisions().first()
            _state.value = AlbumsUiState(loading = false, albums = albumsOf(items, decisions, albums.albums.value))
        }
    }

    /** Why [name] cannot be used for an album, or null when it can. [except] is the album being renamed. */
    fun nameProblem(name: String, except: String? = null): AlbumNameProblem? =
        albumNameProblem(name, _state.value.albums.map { it.name }, except)

    /**
     * Puts [items] in [album]. A name that matches an existing album, ignoring case, joins that album; any other
     * name starts a new one with [cover] (the first of [items] when null) as its picture.
     */
    fun add(items: List<MediaItem>, album: String, cover: Long?) {
        writeScope.launchCatching(onError = {}) { albums.add(album, items, cover) }
    }
}
