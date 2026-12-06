package dev.photocleaner

import android.app.Application
import android.content.Context
import androidx.room.Room
import dev.photocleaner.data.MediaRepository
import dev.photocleaner.data.db.AppDatabase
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
    private val database: AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "photocleaner.db").build()

    val mediaRepository = MediaRepository(
        source = MediaStoreSource(context.contentResolver),
        decisions = database.decisionDao(),
    )
}
