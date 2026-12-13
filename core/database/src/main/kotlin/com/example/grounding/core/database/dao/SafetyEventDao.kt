package com.example.grounding.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.grounding.core.database.entity.SafetyEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SafetyEventDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: SafetyEventEntity)

    @Query("SELECT * FROM safety_event ORDER BY recordedAtEpochMs DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<SafetyEventEntity>>

    @Query("DELETE FROM safety_event WHERE recordedAtEpochMs < :cutoffEpochMs")
    suspend fun deleteOlderThan(cutoffEpochMs: Long)

    @Query("DELETE FROM safety_event")
    suspend fun deleteAll()
}
