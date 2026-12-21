// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

/** An interface on purpose: unit tests supply an in-memory fake. */
@Dao
interface AlbumDao {

    @Query("SELECT * FROM album")
    suspend fun albums(): List<AlbumEntity>

    /** Every membership: one row per item put in an album, so a short list. */
    @Query("SELECT * FROM album_item")
    suspend fun items(): List<AlbumItemEntity>

    @Upsert
    suspend fun upsertAlbum(row: AlbumEntity)

    @Query("DELETE FROM album WHERE albumKey = :key")
    suspend fun deleteAlbum(key: String)

    @Upsert
    suspend fun upsertItems(rows: List<AlbumItemEntity>)

    /** Call it in blocks: SQLite limits the number of bound ids. */
    @Query("DELETE FROM album_item WHERE albumKey = :key AND mediaId IN (:ids)")
    suspend fun deleteItems(key: String, ids: List<Long>)

    @Query("DELETE FROM album_item WHERE albumKey = :key")
    suspend fun deleteItemsOf(key: String)

    @Query("UPDATE album_item SET albumKey = :newKey WHERE albumKey = :oldKey")
    suspend fun moveItems(oldKey: String, newKey: String)
}
