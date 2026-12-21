// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.repository.FavoriteRepository
import dev.photocleaner.domain.repository.MediaSource
import dev.photocleaner.domain.write.MediaWrite
import dev.photocleaner.domain.write.WriteCoordinator
import dev.photocleaner.domain.write.WriteItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Favourites kept in the system's media database; every write is confirmed by reading the mark back. */
class FavoriteRepositoryImpl(private val source: MediaSource) : FavoriteRepository {

    private val marked = MutableStateFlow<Set<Long>>(emptySet())

    override val favorites: StateFlow<Set<Long>> = marked

    override val writes = WriteCoordinator(
        settle = { write, batch ->
            // The dialog's answer is not trusted: only what the system now reports counts.
            val now = source.favoriteIds()
            marked.value = now
            val wanted = (write as MediaWrite.Favorite).value
            batch.filter { (it.id in now) == wanted }
        },
    )

    override suspend fun refresh() {
        marked.value = source.favoriteIds()
    }

    override fun set(items: List<MediaItem>, favorite: Boolean) {
        val current = marked.value
        val changing = items.filter { (it.id in current) != favorite }
        writes.start(MediaWrite.Favorite(favorite), changing.map { WriteItem(it.id, it.type, it.sizeBytes) })
    }
}
