package com.example.grounding.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.grounding.core.database.entity.GroundingSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GroundingSessionDao {
    @Insert
    suspend fun insert(session: GroundingSessionEntity)

    @Query("SELECT * FROM grounding_session ORDER BY startedAtEpochMs DESC")
    fun observeAll(): Flow<List<GroundingSessionEntity>>

    @Query("DELETE FROM grounding_session")
    suspend fun deleteAll()
}
