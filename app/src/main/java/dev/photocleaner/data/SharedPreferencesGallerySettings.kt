package dev.photocleaner.data

import android.content.Context
import dev.photocleaner.domain.repository.DEFAULT_GRID_COLUMNS
import dev.photocleaner.domain.repository.GallerySettings
import dev.photocleaner.domain.repository.MAX_GRID_COLUMNS
import dev.photocleaner.domain.repository.MIN_GRID_COLUMNS
import dev.photocleaner.domain.repository.clampGridColumns

/** [GallerySettings] kept in the app's private preferences (not backed up, like the rest of the app's data). */
class SharedPreferencesGallerySettings(context: Context) : GallerySettings {

    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override var columns: Int
        get() = prefs.getInt(KEY_COLUMNS, DEFAULT_GRID_COLUMNS).takeIf { it in MIN_GRID_COLUMNS..MAX_GRID_COLUMNS }
            ?: DEFAULT_GRID_COLUMNS
        set(value) {
            prefs.edit().putInt(KEY_COLUMNS, clampGridColumns(value)).apply()
        }

    private companion object {
        const val FILE = "gallery_prefs"
        const val KEY_COLUMNS = "columns"
    }
}
