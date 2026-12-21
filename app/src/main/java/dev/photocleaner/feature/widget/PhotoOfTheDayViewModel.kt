// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.feature.widget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.model.WidgetSource
import dev.photocleaner.domain.repository.AlbumRepository
import dev.photocleaner.domain.repository.WidgetSettings
import dev.photocleaner.domain.util.launchCatching
import dev.photocleaner.domain.widget.WidgetPhotos
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PhotoOfTheDayUiState(
    val loading: Boolean = true,
    val source: WidgetSource = WidgetSource(),
    /** The albums the user can pick, by name. */
    val albums: List<String> = emptyList(),
    /** How many photos the chosen source offers. */
    val count: Int = 0,
    /** The photo the widget shows today; null while there is none to show. */
    val today: MediaItem? = null,
)

/** Where the photo of the day comes from: the choices, how many photos they give, and today's photo. */
class PhotoOfTheDayViewModel(
    private val photos: WidgetPhotos,
    private val settings: WidgetSettings,
    private val albums: AlbumRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(PhotoOfTheDayUiState())
    val state: StateFlow<PhotoOfTheDayUiState> = _state.asStateFlow()

    fun load() {
        viewModelScope.launchCatching(onError = { _state.value = _state.value.copy(loading = false) }) {
            albums.refresh()
            show(settings.source(), albums.albums.value.map { it.name })
        }
    }

    /** Changes the source with [change], saves it, and shows the new count and today's photo. */
    fun update(change: (WidgetSource) -> WidgetSource) {
        val source = change(_state.value.source)
        _state.value = _state.value.copy(source = source)
        viewModelScope.launchCatching(onError = {}) {
            settings.setSource(source)
            show(source, _state.value.albums)
        }
    }

    private suspend fun show(source: WidgetSource, albumNames: List<String>) {
        _state.value = PhotoOfTheDayUiState(
            loading = false,
            source = source,
            albums = albumNames,
            count = photos.pool(source).size,
            today = photos.refresh(force = false),
        )
    }
}
