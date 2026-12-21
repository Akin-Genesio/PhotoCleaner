// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.model.Decision
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.shownInGallery
import dev.photocleaner.domain.repository.FavoriteRepository
import dev.photocleaner.domain.repository.MediaRepository
import dev.photocleaner.domain.repository.NoFavorites
import dev.photocleaner.domain.util.launchCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Which items the viewer swipes through. */
sealed interface ViewerSource {
    /** Everything of a choice (all, a category, a month), as in the grid. */
    data class Filter(val filter: MediaFilter) : ViewerSource

    /** A fixed list of photos, in this order: the shots of one burst. */
    data class Ids(val ids: List<Long>) : ViewerSource
}

data class ViewerUiState(
    val loading: Boolean = true,
    val error: Boolean = false,
    /** The items of the chosen filter that are not in the trash, newest first: what the user swipes through. */
    val items: List<MediaItem> = emptyList(),
    /** Where the viewer opens: the position of the item that was tapped. */
    val startIndex: Int = 0,
    val decisions: Map<Long, Decision> = emptyMap(),
    /** True once a decision could not be saved. */
    val saveFailed: Boolean = false,
)

/**
 * Full-screen viewer behind the grid or a burst: opens at the item that was tapped, swipes through the
 * items of the same [source], and lets the user send the current one to the trash or keep it.
 *
 * @param startId the item to open at; an id that is no longer there opens the first item.
 * @param writeScope where decisions are saved; it should outlive this ViewModel.
 */
class ViewerViewModel(
    private val repository: MediaRepository,
    private val source: ViewerSource,
    private val startId: Long,
    writeScope: CoroutineScope? = null,
    private val favoriteRepository: FavoriteRepository = NoFavorites,
) : ViewModel() {

    private val writeScope: CoroutineScope = writeScope ?: viewModelScope

    /** The ids marked as favourites, for the heart of the page on screen. */
    val favorites: StateFlow<Set<Long>> get() = favoriteRepository.favorites

    private class Loaded(val items: List<MediaItem>)

    private val loaded = MutableStateFlow<Loaded?>(null)
    private val failed = MutableStateFlow(false)
    private val saveFailed = MutableStateFlow(false)

    val state: StateFlow<ViewerUiState> = combine(
        loaded,
        failed,
        repository.observeDecisions(),
        saveFailed,
    ) { load, error, decisions, saveError ->
        // The same set as the grid, so trashing the item on screen makes it leave.
        val shown = load?.items.orEmpty().shownInGallery(decisions)
        ViewerUiState(
            loading = load == null && !error,
            error = error,
            items = shown,
            startIndex = shown.indexOfFirst { it.id == startId }.coerceAtLeast(0),
            decisions = decisions,
            saveFailed = saveError,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ViewerUiState())

    init {
        load()
    }

    fun load() {
        failed.value = false
        viewModelScope.launchCatching(onError = { failed.value = true }) {
            loaded.value = Loaded(
                when (source) {
                    is ViewerSource.Filter -> repository.loadAll(source.filter)
                    is ViewerSource.Ids -> {
                        val byId = repository.loadAll(MediaFilter.All).associateBy { it.id }
                        source.ids.mapNotNull { byId[it] }
                    }
                },
            )
        }
    }

    fun trash(item: MediaItem) = decide(item, Decision.TRASH)

    fun keep(item: MediaItem) = decide(item, Decision.KEEP)

    /** The heart: adds [item] to the favourites, or takes it out when it already is one. It decides nothing. */
    fun toggleFavorite(item: MediaItem) {
        favoriteRepository.toggle(listOf(item))
    }

    private fun decide(item: MediaItem, decision: Decision) {
        writeScope.launchCatching(onError = { saveFailed.value = true }) {
            repository.decideAll(listOf(item), decision, within = (source as? ViewerSource.Filter)?.filter ?: MediaFilter.All)
        }
    }
}
