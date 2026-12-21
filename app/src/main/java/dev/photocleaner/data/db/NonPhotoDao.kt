// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

/** An interface on purpose: unit tests supply an in-memory fake. */
@Dao
interface NonPhotoDao {

    /** The saved verdicts of the listed pictures. Call it in blocks: SQLite limits the number of bound ids. */
    @Query("SELECT * FROM non_photo WHERE mediaId IN (:ids)")
    suspend fun rowsOf(ids: List<Long>): List<NonPhotoEntity>

    @Upsert
    suspend fun upsertAll(rows: List<NonPhotoEntity>)
}
