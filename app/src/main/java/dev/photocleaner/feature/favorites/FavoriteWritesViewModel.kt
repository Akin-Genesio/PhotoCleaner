package dev.photocleaner.feature.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.repository.FavoriteRepository
import dev.photocleaner.domain.write.WriteCoordinator
import kotlinx.coroutines.launch

/**
 * What lets any screen mark a favourite: the system's confirmation (when the app does not manage media) must be
 * shown by something that outlives the screens, so the app's one host shows it for the writes this exposes.
 */
class FavoriteWritesViewModel(private val favorites: FavoriteRepository) : ViewModel() {

    val writes: WriteCoordinator get() = favorites.writes

    fun onResult(allowed: Boolean) {
        viewModelScope.launch { favorites.onWriteResult(allowed) }
    }

    fun onFailed() = favorites.onWriteFailed()
}
