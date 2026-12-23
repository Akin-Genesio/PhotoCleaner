// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.navigation

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.photocleaner.AppContainer
import dev.photocleaner.PhotoCleanerApp
import dev.photocleaner.domain.model.MediaFilter
import dev.photocleaner.domain.model.SimilarKind
import dev.photocleaner.feature.albums.AlbumsViewModel
import dev.photocleaner.feature.gallery.GalleryViewModel
import dev.photocleaner.feature.gallery.ViewerSource
import dev.photocleaner.feature.gallery.ViewerViewModel
import dev.photocleaner.feature.home.TrashBadgeViewModel
import dev.photocleaner.feature.review.ReviewCelebrations
import dev.photocleaner.feature.review.ReviewViewModel
import dev.photocleaner.feature.settings.AccessViewModel
import dev.photocleaner.feature.settings.ThemeViewModel
import dev.photocleaner.platform.canManageMedia
import dev.photocleaner.platform.manageMediaAvailable
import dev.photocleaner.feature.reminder.ReminderViewModel
import dev.photocleaner.feature.reviewed.ReviewedViewModel
import dev.photocleaner.reminder.MediaReminderWork
import dev.photocleaner.reminder.ReminderNotification
import dev.photocleaner.feature.nonphoto.NonPhotoViewModel
import dev.photocleaner.feature.similar.SimilarViewModel
import dev.photocleaner.feature.stats.GalleryStatsViewModel
import dev.photocleaner.feature.trash.TrashViewModel
import dev.photocleaner.feature.vault.VaultMoveViewModel
import dev.photocleaner.feature.vault.VaultViewModel
import dev.photocleaner.platform.VaultAuth
import dev.photocleaner.feature.widget.PhotoOfTheDayViewModel

/*
 * The composition root for screens: the only place that knows how a ViewModel is built from the
 * app's dependencies. Screens just receive their ViewModel.
 */

private fun CreationExtras.container(): AppContainer = (this[APPLICATION_KEY] as PhotoCleanerApp).container

internal val statsViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
    initializer { container().let { GalleryStatsViewModel(it.mediaRepository, it.reviewerProgress) } }
}

internal val trashBadgeViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
    initializer { TrashBadgeViewModel(container().trashRepository) }
}

internal fun reviewViewModelFactory(filter: MediaFilter): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val container = container()
        ReviewViewModel(
            container.mediaRepository, filter, container.applicationScope, container.favoriteRepository, container.sortPreference,
            ReviewCelebrations(container.mediaRepository, container.reviewerProgress),
            freed = container.trashRepository.observeFreedBytes(),
        )
    }
}

internal fun trashViewModelFactory(canPrune: Boolean): ViewModelProvider.Factory = viewModelFactory {
    initializer { TrashViewModel(container().trashRepository, canPrune) }
}

internal fun galleryViewModelFactory(filter: MediaFilter): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val container = container()
        GalleryViewModel(container.mediaRepository, filter, container.gallerySettings, container.applicationScope, favoriteRepository = container.favoriteRepository, albumRepository = container.albumRepository, sortPreference = container.sortPreference)
    }
}

internal fun viewerViewModelFactory(source: ViewerSource, startId: Long): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val container = container()
        ViewerViewModel(container.mediaRepository, source, startId, container.applicationScope, container.favoriteRepository)
    }
}

internal fun similarViewModelFactory(kind: SimilarKind): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val container = container()
        SimilarViewModel(container.mediaRepository, container.photoAnalysisRepository, kind, container.applicationScope, favoriteRepository = container.favoriteRepository)
    }
}

internal val nonPhotoViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val container = container()
        NonPhotoViewModel(container.mediaRepository, container.nonPhotoRepository, container.applicationScope)
    }
}

internal val reviewedViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
    initializer { ReviewedViewModel(container().mediaRepository, container().applicationScope) }
}

internal val photoOfTheDayViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val container = container()
        PhotoOfTheDayViewModel(container.widgetPhotos, container.widgetSettings, container.albumRepository)
    }
}

internal val vaultMoveViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val container = container()
        val app = this[APPLICATION_KEY] as PhotoCleanerApp
        VaultMoveViewModel(
            container.vaultMover, container.vaultLock, container.vaultSettings,
            screenLockAvailable = { VaultAuth.available(app) },
        )
    }
}

internal val vaultViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val container = container()
        VaultViewModel(container.vaultRepository, container.vaultLock, container.applicationScope)
    }
}

internal val reminderViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val app = this[APPLICATION_KEY] as PhotoCleanerApp
        ReminderViewModel(
            app.container.reminderSettings,
            schedule = { on -> MediaReminderWork.sync(app, on) },
            notificationsAllowed = { ReminderNotification.allowed(app) },
        )
    }
}

internal val themeViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
    initializer { ThemeViewModel((this[APPLICATION_KEY] as PhotoCleanerApp).container.themeSettings) }
}

internal val accessViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val app = this[APPLICATION_KEY] as PhotoCleanerApp
        AccessViewModel(app.container.mediaAccessSettings, available = manageMediaAvailable, isGranted = { canManageMedia(app) })
    }
}


internal val albumsViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val container = container()
        AlbumsViewModel(container.albumRepository, container.mediaRepository, container.applicationScope)
    }
}
