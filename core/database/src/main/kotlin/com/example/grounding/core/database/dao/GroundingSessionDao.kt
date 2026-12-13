package com.example.grounding.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.grounding.core.database.entity.GroundingSessionEntity
import com.example.grounding.core.database.entity.SessionWithFeedbackRow
import kotlinx.coroutines.flow.Flow

@Dao
interface GroundingSessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: GroundingSessionEntity)

    @Query("SELECT * FROM grounding_session WHERE id = :id")
    suspend fun findById(id: String): GroundingSessionEntity?

    @Transaction
    @Query("SELECT * FROM grounding_session ORDER BY startedAtEpochMs DESC")
    fun observeAllWithFeedback(): Flow<List<SessionWithFeedbackRow>>

    @Query("DELETE FROM grounding_session WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM grounding_session")
    suspend fun deleteAll()
}
