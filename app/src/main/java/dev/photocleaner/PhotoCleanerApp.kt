package dev.photocleaner

import android.app.Application
import android.content.Context
import dev.photocleaner.data.media.MediaSource
import dev.photocleaner.data.media.MediaStoreSource

class PhotoCleanerApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Manual dependency container; swap for Hilt only if the graph outgrows this. */
class AppContainer(context: Context) {
    val mediaSource: MediaSource = MediaStoreSource(context.contentResolver)
}
