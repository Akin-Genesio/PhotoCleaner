// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

/** An interface on purpose: unit tests supply an in-memory fake. */
@Dao
interface PhotoScoreDao {

    /** The saved scores of the listed photos. Call it in blocks: SQLite limits the number of bound ids. */
    @Query("SELECT * FROM photo_score WHERE mediaId IN (:ids)")
    suspend fun scoresOf(ids: List<Long>): List<PhotoScoreEntity>

    @Upsert
    suspend fun upsertAll(rows: List<PhotoScoreEntity>)
}
