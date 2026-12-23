// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner

import android.app.Application
import android.content.Context
import androidx.room.Room
import dev.photocleaner.data.AlbumRepositoryImpl
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import dev.photocleaner.data.DataStoreWidgetSettings
import dev.photocleaner.data.FavoriteRepositoryImpl
import dev.photocleaner.domain.repository.WidgetSettings
import dev.photocleaner.domain.widget.WidgetPhotos
import dev.photocleaner.data.MediaRepositoryImpl
import dev.photocleaner.data.SharedPreferencesGallerySettings
import dev.photocleaner.data.SharedPreferencesThemeSettings
import dev.photocleaner.data.NonPhotoAnalyzer
import dev.photocleaner.data.NonPhotoRepositoryImpl
import dev.photocleaner.data.SharedPreferencesMediaAccessSettings
import dev.photocleaner.domain.repository.NonPhotoRepository
import dev.photocleaner.data.SharedPreferencesReminderSettings
import dev.photocleaner.data.SharedPreferencesReviewerLog
import dev.photocleaner.domain.reviewer.ReviewerProgress
import dev.photocleaner.domain.reminder.MediaReminderCheck
import dev.photocleaner.domain.repository.ReminderSettings
import dev.photocleaner.data.PhotoAnalysisRepositoryImpl
import dev.photocleaner.data.analyzeThumbnail
import dev.photocleaner.data.TrashRepositoryImpl
import dev.photocleaner.domain.repository.GallerySettings
import dev.photocleaner.domain.repository.ThemeSettings
import dev.photocleaner.domain.repository.MediaAccessSettings
import dev.photocleaner.domain.repository.MediaRepository
import dev.photocleaner.domain.repository.AlbumRepository
import dev.photocleaner.domain.repository.FavoriteRepository
import dev.photocleaner.domain.repository.PhotoAnalysisRepository
import dev.photocleaner.domain.repository.SortPreference
import dev.photocleaner.domain.repository.TrashRepository
import dev.photocleaner.data.db.AppDatabase
import dev.photocleaner.data.db.MIGRATION_4_6
import dev.photocleaner.data.db.MIGRATION_5_6
import dev.photocleaner.data.media.MediaStoreSource
import dev.photocleaner.data.SharedPreferencesVaultSettings
import dev.photocleaner.data.VaultFileStore
import dev.photocleaner.data.VaultRepositoryImpl
import dev.photocleaner.domain.repository.VaultRepository
import dev.photocleaner.domain.repository.VaultSettings
import dev.photocleaner.domain.vault.VaultLock
import dev.photocleaner.domain.vault.VaultMover
import java.io.File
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
        Room.databaseBuilder(context, AppDatabase::class.java, "photocleaner.db")
            .addMigrations(MIGRATION_4_6, MIGRATION_5_6)
            .build()

    private val mediaSource = MediaStoreSource(context.contentResolver)
    private val decisions = database.decisionDao()

    /**
     * Outlives every screen. Decisions are saved in this scope, so one still being written is not
     * cancelled when the user leaves the review and its ViewModel is discarded.
     */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)


    val favoriteRepository: FavoriteRepository = FavoriteRepositoryImpl(mediaSource)

    val albumRepository: AlbumRepository = AlbumRepositoryImpl(database.albumDao())

    val mediaRepository: MediaRepository = MediaRepositoryImpl(
        source = mediaSource,
        decisions = decisions,
        favorites = favoriteRepository,
        albums = albumRepository,
        cachedHashes = { items -> photoAnalysisRepository.cachedHashesOf(items) },
        sortOrder = { sortPreference.order.value },
    )

    val trashRepository: TrashRepository = TrashRepositoryImpl(source = mediaSource, decisions = decisions)

    val gallerySettings: GallerySettings = SharedPreferencesGallerySettings(context)

    /** The order the user chose for the review and the grid, shared by all screens. */
    val sortPreference = SortPreference(gallerySettings.sortOrder) { gallerySettings.sortOrder = it }

    val mediaAccessSettings: MediaAccessSettings = SharedPreferencesMediaAccessSettings(context)

    val widgetSettings: WidgetSettings =
        DataStoreWidgetSettings(PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("widget") })

    val widgetPhotos: WidgetPhotos by lazy { WidgetPhotos(mediaRepository, favoriteRepository, albumRepository, widgetSettings) }

    /** Open or closed; lives as long as the process, so the vault is closed after the app is killed. */
    val vaultLock = VaultLock()

    val vaultSettings: VaultSettings = SharedPreferencesVaultSettings(context)

    val vaultRepository: VaultRepository = VaultRepositoryImpl(
        dao = database.vaultDao(),
        files = VaultFileStore(File(context.filesDir, "vault")),
        source = mediaSource,
        decisions = decisions,
    )

    val vaultMover = VaultMover(vaultRepository)

    val reviewerLog = SharedPreferencesReviewerLog(context)

    val reviewerProgress = ReviewerProgress(reviewerLog)

    val reminderSettings: ReminderSettings = SharedPreferencesReminderSettings(context)
    val themeSettings: ThemeSettings = SharedPreferencesThemeSettings(context)

    val mediaReminder = MediaReminderCheck(mediaSource, reminderSettings)

    private val nonPhotoAnalyzer = NonPhotoAnalyzer(context.contentResolver)

    val nonPhotoRepository: NonPhotoRepository = NonPhotoRepositoryImpl(
        dao = database.nonPhotoDao(),
        judge = nonPhotoAnalyzer::analyze,
    )

    val photoAnalysisRepository: PhotoAnalysisRepository = PhotoAnalysisRepositoryImpl(
        scores = database.photoScoreDao(),
        hashes = database.photoHashDao(),
        analyze = { item -> analyzeThumbnail(context.contentResolver, item) },
    )
}
