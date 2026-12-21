// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data

import dev.photocleaner.data.db.AlbumDao
import dev.photocleaner.data.db.AlbumEntity
import dev.photocleaner.data.db.AlbumItemEntity
import dev.photocleaner.domain.model.AlbumRecord
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.repository.AlbumRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val IDS_PER_QUERY = 500

/** Albums kept in Room: a row per album and a row per item in it. Nothing touches the files. */
class AlbumRepositoryImpl(private val dao: AlbumDao) : AlbumRepository {

    private val records = MutableStateFlow<List<AlbumRecord>>(emptyList())

    override val albums: StateFlow<List<AlbumRecord>> = records

    override suspend fun refresh() {
        val members = dao.items().groupBy({ it.albumKey }, { it.mediaId })
        records.value = dao.albums().map { AlbumRecord(it.name, it.coverId, members[it.albumKey].orEmpty().toSet()) }
    }

    override suspend fun add(name: String, items: List<MediaItem>, cover: Long?) {
        if (items.isEmpty()) return
        val existing = dao.albums().firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
        val key = existing?.albumKey ?: name.trim().lowercase()
        if (existing == null) dao.upsertAlbum(AlbumEntity(key, name.trim(), cover ?: items.first().id))
        dao.upsertItems(items.map { AlbumItemEntity(key, it.id) })
        refresh()
    }

    override suspend fun remove(name: String, items: List<MediaItem>) {
        val key = keyOf(name) ?: return
        items.map { it.id }.chunked(IDS_PER_QUERY).forEach { dao.deleteItems(key, it) }
        refresh()
    }

    override suspend fun rename(name: String, newName: String) {
        val old = dao.albums().firstOrNull { it.name.equals(name, ignoreCase = true) } ?: return
        val newKey = newName.trim().lowercase()
        dao.upsertAlbum(AlbumEntity(newKey, newName.trim(), old.coverId))
        if (newKey != old.albumKey) {
            dao.moveItems(old.albumKey, newKey)
            dao.deleteAlbum(old.albumKey)
        }
        refresh()
    }

    override suspend fun delete(name: String) {
        val key = keyOf(name) ?: return
        dao.deleteItemsOf(key)
        dao.deleteAlbum(key)
        refresh()
    }

    override suspend fun setCover(name: String, mediaId: Long) {
        val album = dao.albums().firstOrNull { it.name.equals(name, ignoreCase = true) } ?: return
        dao.upsertAlbum(album.copy(coverId = mediaId))
        refresh()
    }

    private suspend fun keyOf(name: String): String? = dao.albums().firstOrNull { it.name.equals(name, ignoreCase = true) }?.albumKey
}
