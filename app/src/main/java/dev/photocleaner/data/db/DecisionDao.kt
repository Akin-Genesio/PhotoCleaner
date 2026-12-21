// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.photocleaner.domain.model.Decision
import kotlinx.coroutines.flow.Flow

/** An interface on purpose: unit tests supply an in-memory fake without touching Android. */
@Dao
interface DecisionDao {

    /** Inserts, or replaces the row with the same `mediaId`. */
    @Upsert
    suspend fun upsert(entity: DecisionEntity)

    /** Inserts or replaces many rows in one transaction. */
    @Upsert
    suspend fun upsertAll(entities: List<DecisionEntity>)

    @Query("DELETE FROM media_decision WHERE mediaId = :mediaId")
    suspend fun delete(mediaId: Long)

    @Query("DELETE FROM media_decision WHERE mediaId IN (:ids)")
    suspend fun deleteAll(ids: List<Long>)

    /** Id and decision of every row, re-emitted whenever the table changes. */
    @Query("SELECT mediaId, decision FROM media_decision")
    fun observeDecisions(): Flow<List<DecisionRef>>

    /** Id and decision of every row, once. */
    @Query("SELECT mediaId, decision FROM media_decision")
    suspend fun allDecisions(): List<DecisionRef>

    /** Id and decision of the listed rows. Call it in blocks: SQLite limits the number of bound ids. */
    @Query("SELECT mediaId, decision FROM media_decision WHERE mediaId IN (:ids)")
    suspend fun decisionsOf(ids: List<Long>): List<DecisionRef>

    @Query("SELECT mediaId FROM media_decision")
    suspend fun decidedIds(): List<Long>

    @Query("SELECT COUNT(*) FROM media_decision WHERE decision = :decision")
    suspend fun count(decision: Decision): Int

    /** Rows with the given decision, most recently decided first (the id breaks ties, newest photo first). */
    @Query("SELECT * FROM media_decision WHERE decision = :decision ORDER BY decidedAt DESC, mediaId DESC")
    fun observe(decision: Decision): Flow<List<DecisionEntity>>

    @Query("SELECT COUNT(*) FROM media_decision WHERE decision = :decision")
    fun observeCount(decision: Decision): Flow<Int>

    /** Total size of the photos with the given decision; 0 when there are none. */
    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM media_decision WHERE decision = :decision")
    fun observeBytes(decision: Decision): Flow<Long>

    /** Changes the decision of the listed photos, but only those currently at [from]. */
    @Query("UPDATE media_decision SET decision = :to WHERE decision = :from AND mediaId IN (:ids)")
    suspend fun move(ids: List<Long>, from: Decision, to: Decision)

    /** Forgets the listed photos, but only those currently holding [decision]. */
    @Query("DELETE FROM media_decision WHERE decision = :decision AND mediaId IN (:ids)")
    suspend fun deleteWhere(ids: List<Long>, decision: Decision)
}
