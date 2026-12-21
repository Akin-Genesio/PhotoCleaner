// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.photocleaner.domain.model.Category
import dev.photocleaner.domain.model.PhotoOfTheDay
import dev.photocleaner.domain.model.WidgetSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

class DataStoreWidgetSettingsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun settings(name: String = "widget") =
        DataStoreWidgetSettings(PreferenceDataStoreFactory.create { File(folder.root, "$name.preferences_pb") })

    @Test
    fun `before anything is saved the defaults hold and no photo is on show`() = runBlocking {
        val settings = settings()

        assertEquals(WidgetSource(), settings.source())
        assertNull(settings.current())
    }

    @Test
    fun `the source and the photo of the day are saved`() = runBlocking {
        val settings = settings()
        val source = WidgetSource(all = false, categories = setOf(Category.WhatsApp), albums = setOf("Viagem"), favorites = true, onlyKept = true)

        settings.setSource(source)
        settings.setCurrent(PhotoOfTheDay(42, LocalDate.of(2026, 12, 9)))

        assertEquals(source, settings.source())
        assertEquals(PhotoOfTheDay(42, LocalDate.of(2026, 12, 9)), settings.current())
    }

    @Test
    fun `an empty choice of categories is kept as empty, not turned back into the default`() = runBlocking {
        val settings = settings()

        settings.setSource(WidgetSource(categories = emptySet()))

        assertEquals(emptySet<Category>(), settings.source().categories)
    }
}
