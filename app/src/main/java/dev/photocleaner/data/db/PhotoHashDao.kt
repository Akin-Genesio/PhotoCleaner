// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

/** An interface on purpose: unit tests supply an in-memory fake. */
@Dao
interface PhotoHashDao {

    /** The saved hashes of the listed photos. Call it in blocks: SQLite limits the number of bound ids. */
    @Query("SELECT * FROM photo_hash WHERE mediaId IN (:ids)")
    suspend fun hashesOf(ids: List<Long>): List<PhotoHashEntity>

    @Upsert
    suspend fun upsertAll(rows: List<PhotoHashEntity>)
}
