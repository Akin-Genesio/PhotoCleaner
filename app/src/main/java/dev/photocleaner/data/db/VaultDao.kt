// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** An interface on purpose: unit tests supply an in-memory fake. */
@Dao
interface VaultDao {

    @Query("SELECT * FROM vault_item WHERE committed = 1 ORDER BY addedAt DESC, uuid")
    fun observeCommitted(): Flow<List<VaultItemEntity>>

    @Query("SELECT * FROM vault_item WHERE committed = 0")
    suspend fun unfinished(): List<VaultItemEntity>

    @Query("SELECT * FROM vault_item WHERE uuid IN (:uuids)")
    suspend fun byUuid(uuids: List<String>): List<VaultItemEntity>

    @Insert
    suspend fun insert(row: VaultItemEntity)

    @Query("UPDATE vault_item SET committed = 1 WHERE uuid = :uuid")
    suspend fun commit(uuid: String)

    @Query("DELETE FROM vault_item WHERE uuid = :uuid")
    suspend fun delete(uuid: String)
}
