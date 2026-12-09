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
import dev.photocleaner.feature.gallery.GalleryViewModel
import dev.photocleaner.feature.gallery.ViewerSource
import dev.photocleaner.feature.gallery.ViewerViewModel
import dev.photocleaner.feature.home.TrashBadgeViewModel
import dev.photocleaner.feature.review.ReviewViewModel
import dev.photocleaner.feature.reviewed.ReviewedViewModel
import dev.photocleaner.feature.similar.SimilarViewModel
import dev.photocleaner.feature.stats.GalleryStatsViewModel
import dev.photocleaner.feature.trash.TrashViewModel

/*
 * The composition root for screens: the only place that knows how a ViewModel is built from the
 * app's dependencies. Screens just receive their ViewModel.
 */

private fun CreationExtras.container(): AppContainer = (this[APPLICATION_KEY] as PhotoCleanerApp).container

internal val statsViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
    initializer { GalleryStatsViewModel(container().mediaRepository) }
}

internal val trashBadgeViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
    initializer { TrashBadgeViewModel(container().trashRepository) }
}

internal fun reviewViewModelFactory(filter: MediaFilter): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val container = container()
        ReviewViewModel(container.mediaRepository, filter, container.applicationScope)
    }
}

internal fun trashViewModelFactory(canPrune: Boolean): ViewModelProvider.Factory = viewModelFactory {
    initializer { TrashViewModel(container().trashRepository, canPrune) }
}

internal fun galleryViewModelFactory(filter: MediaFilter): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val container = container()
        GalleryViewModel(container.mediaRepository, filter, container.gallerySettings, container.applicationScope)
    }
}

internal fun viewerViewModelFactory(source: ViewerSource, startId: Long): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val container = container()
        ViewerViewModel(container.mediaRepository, source, startId, container.applicationScope)
    }
}

internal fun similarViewModelFactory(kind: SimilarKind): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val container = container()
        SimilarViewModel(container.mediaRepository, container.photoAnalysisRepository, kind, container.applicationScope)
    }
}

internal val reviewedViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
    initializer { ReviewedViewModel(container().mediaRepository, container().applicationScope) }
}
