package dev.photocleaner.data

import android.content.Context
import dev.photocleaner.domain.repository.MediaAccessSettings

/** [MediaAccessSettings] kept in the app's private preferences (not backed up, like the rest of the app's data). */
class SharedPreferencesMediaAccessSettings(context: Context) : MediaAccessSettings {

    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override var promptAnswered: Boolean
        get() = prefs.getBoolean(KEY_ANSWERED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_ANSWERED, value).apply()
        }

    private companion object {
        const val FILE = "access_prefs"
        const val KEY_ANSWERED = "prompt_answered"
    }
}
