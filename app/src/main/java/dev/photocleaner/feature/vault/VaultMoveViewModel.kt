package dev.photocleaner.feature.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.repository.VaultRepository
import dev.photocleaner.domain.repository.VaultSettings
import dev.photocleaner.domain.util.launchCatching
import dev.photocleaner.domain.vault.VaultLock
import dev.photocleaner.domain.vault.VaultMover
import dev.photocleaner.domain.write.WriteCoordinator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the user is told when a move ends. */
sealed interface VaultMoveMessage {
    /** [count] of the [asked] items are in the vault now. */
    data class Moved(val count: Int, val asked: Int) : VaultMoveMessage

    /** The phone has no screen lock, so the vault cannot be locked with anything. */
    data object NoScreenLock : VaultMoveMessage

    /** Nothing could be copied. */
    data object Failed : VaultMoveMessage
}

/** What the user is asked to confirm before anything is copied or deleted. */
data class VaultMoveConfirmation(val count: Int, val names: List<String>)

data class VaultMoveUiState(
    /** The user must confirm which items are about to leave the gallery for the vault. */
    val confirmation: VaultMoveConfirmation? = null,
    /** The first-time explanation is due before the move goes on. */
    val needsNotice: Boolean = false,
    /** The phone's lock must be passed before the move goes on. */
    val needsAuth: Boolean = false,
    val message: VaultMoveMessage? = null,
)

/**
 * Putting items in the vault from any screen. A request goes through four gates, in order: the user's confirmation of
 * which items go (the originals are deleted, and when the app manages media the system asks nothing more), the
 * first-time notice, the phone's lock, and then the move itself (copy, then the deletion of the originals). The app's
 * one host shows the confirmation, the notice, the lock and the system's deletion dialog.
 */
class VaultMoveViewModel(
    private val mover: VaultMover,
    private val vault: VaultRepository,
    private val lock: VaultLock,
    private val settings: VaultSettings,
    private val screenLockAvailable: () -> Boolean,
) : ViewModel() {

    val writes: WriteCoordinator get() = mover.writes

    private val _state = MutableStateFlow(VaultMoveUiState())
    val state: StateFlow<VaultMoveUiState> = _state.asStateFlow()

    private var pending: List<MediaItem> = emptyList()
    private var countBefore = 0
    private var asked = 0

    init {
        viewModelScope.launch {
            // A move stopped in the middle (the app killed, say) leaves copies whose originals are still there.
            mover.recover()
            var wasActive = false
            writes.progress.map { it.active }.distinctUntilChanged().collect { active ->
                if (wasActive && !active) finish()
                wasActive = active
            }
        }
    }

    /** Asks to move [items] to the vault. */
    fun request(items: List<MediaItem>) {
        if (items.isEmpty() || writes.active) return
        if (!screenLockAvailable()) {
            _state.update { it.copy(message = VaultMoveMessage.NoScreenLock) }
            return
        }
        pending = items
        _state.update { it.copy(confirmation = VaultMoveConfirmation(items.size, items.take(MAX_NAMES_SHOWN).map(::nameOf))) }
    }

    /** The user confirmed the items named in the confirmation. */
    fun confirm() {
        _state.update { it.copy(confirmation = null) }
        advance()
    }

    fun acceptNotice() {
        settings.noticeAccepted = true
        _state.update { it.copy(needsNotice = false) }
        advance()
    }

    fun authenticated() {
        lock.unlock()
        _state.update { it.copy(needsAuth = false) }
        advance()
    }

    /** The user backed out of the confirmation, the notice or the lock. */
    fun cancel() {
        pending = emptyList()
        _state.update { it.copy(confirmation = null, needsNotice = false, needsAuth = false) }
    }

    fun messageShown() = _state.update { it.copy(message = null) }

    private fun advance() {
        when {
            pending.isEmpty() -> Unit
            !settings.noticeAccepted -> _state.update { it.copy(needsNotice = true) }
            !lock.unlocked.value -> _state.update { it.copy(needsAuth = true) }
            else -> start()
        }
    }

    private fun start() {
        val items = pending
        pending = emptyList()
        viewModelScope.launchCatching(onError = { _state.update { it.copy(message = VaultMoveMessage.Failed) } }) {
            countBefore = vault.items.first().size
            asked = items.size
            if (mover.moveIn(items) == 0) _state.update { it.copy(message = VaultMoveMessage.Failed) }
        }
    }

    /** The deletion of the originals ended, however it did: throw away the copies that lost theirs, then say what came of it. */
    private suspend fun finish() {
        mover.recover()
        val moved = vault.items.first().size - countBefore
        _state.update { it.copy(message = if (moved > 0) VaultMoveMessage.Moved(moved, asked) else VaultMoveMessage.Failed) }
    }
}

private const val MAX_NAMES_SHOWN = 3

private fun nameOf(item: MediaItem): String = item.displayName ?: "#${item.id}"
