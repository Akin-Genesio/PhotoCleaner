package dev.photocleaner

import android.app.Application
import android.content.Context
import androidx.room.Room
import dev.photocleaner.data.MediaRepositoryImpl
import dev.photocleaner.data.SharedPreferencesGallerySettings
import dev.photocleaner.data.SharpnessRepositoryImpl
import dev.photocleaner.data.scoreOfThumbnail
import dev.photocleaner.data.TrashRepositoryImpl
import dev.photocleaner.domain.repository.GallerySettings
import dev.photocleaner.domain.repository.MediaRepository
import dev.photocleaner.domain.repository.SharpnessRepository
import dev.photocleaner.domain.repository.TrashRepository
import dev.photocleaner.data.db.AppDatabase
import dev.photocleaner.data.media.MediaStoreSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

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

    private val mediaSource = MediaStoreSource(context.contentResolver)
    private val decisions = database.decisionDao()

    /**
     * Outlives every screen. Decisions are saved in this scope, so one still being written is not
     * cancelled when the user leaves the review and its ViewModel is discarded.
     */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val mediaRepository: MediaRepository = MediaRepositoryImpl(source = mediaSource, decisions = decisions)

    val trashRepository: TrashRepository = TrashRepositoryImpl(source = mediaSource, decisions = decisions)

    val gallerySettings: GallerySettings = SharedPreferencesGallerySettings(context)

    val sharpnessRepository: SharpnessRepository = SharpnessRepositoryImpl(
        dao = database.photoScoreDao(),
        thumbnailScore = { item -> scoreOfThumbnail(context.contentResolver, item) },
    )
}
