// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import dev.photocleaner.domain.model.Category
import dev.photocleaner.domain.model.PhotoOfTheDay
import dev.photocleaner.domain.model.WidgetSource
import dev.photocleaner.domain.repository.WidgetSettings
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/** [WidgetSettings] kept in a DataStore, so the widget's receiver and worker and the app screen share one store. */
class DataStoreWidgetSettings(private val store: DataStore<Preferences>) : WidgetSettings {

    override suspend fun source(): WidgetSource {
        val prefs = store.data.first()
        val default = WidgetSource()
        if (!prefs.contains(CATEGORIES)) return default.copy(all = prefs[ALL] ?: default.all)
        return WidgetSource(
            all = prefs[ALL] ?: false,
            categories = prefs[CATEGORIES].orEmpty().mapNotNullTo(HashSet()) { name -> Category.entries.firstOrNull { it.name == name } },
            albums = prefs[ALBUMS].orEmpty(),
            favorites = prefs[FAVORITES] ?: false,
            onlyKept = prefs[ONLY_KEPT] ?: false,
        )
    }

    override suspend fun setSource(source: WidgetSource) {
        store.edit {
            it[ALL] = source.all
            it[CATEGORIES] = source.categories.mapTo(HashSet()) { category -> category.name }
            it[ALBUMS] = source.albums
            it[FAVORITES] = source.favorites
            it[ONLY_KEPT] = source.onlyKept
        }
    }

    override suspend fun current(): PhotoOfTheDay? {
        val prefs = store.data.first()
        val id = prefs[CURRENT_ID] ?: return null
        val day = prefs[CURRENT_DAY]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        return PhotoOfTheDay(id, day)
    }

    override suspend fun setCurrent(photo: PhotoOfTheDay) {
        store.edit {
            it[CURRENT_ID] = photo.id
            it[CURRENT_DAY] = photo.day.toString()
        }
    }

    private companion object {
        val ALL = booleanPreferencesKey("all")
        val CATEGORIES = stringSetPreferencesKey("categories")
        val ALBUMS = stringSetPreferencesKey("albums")
        val FAVORITES = booleanPreferencesKey("favorites")
        val ONLY_KEPT = booleanPreferencesKey("only_kept")
        val CURRENT_ID = longPreferencesKey("current_id")
        val CURRENT_DAY = stringPreferencesKey("current_day")
    }
}
