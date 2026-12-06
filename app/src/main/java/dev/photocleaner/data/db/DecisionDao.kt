package dev.photocleaner.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.photocleaner.model.Decision

/** An interface on purpose: unit tests supply an in-memory fake without touching Android. */
@Dao
interface DecisionDao {

    /** Inserts, or replaces the row with the same `mediaId`. */
    @Upsert
    suspend fun upsert(entity: DecisionEntity)

    @Query("DELETE FROM media_decision WHERE mediaId = :mediaId")
    suspend fun delete(mediaId: Long)

    @Query("SELECT mediaId FROM media_decision")
    suspend fun decidedIds(): List<Long>

    @Query("SELECT COUNT(*) FROM media_decision WHERE decision = :decision")
    suspend fun count(decision: Decision): Int
}
