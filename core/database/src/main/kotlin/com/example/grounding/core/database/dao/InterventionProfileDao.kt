package com.example.grounding.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.grounding.core.database.entity.InterventionProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface InterventionProfileDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: InterventionProfileEntity)

    @Query("SELECT * FROM intervention_profile")
    fun observeAll(): Flow<List<InterventionProfileEntity>>

    @Query("DELETE FROM intervention_profile")
    suspend fun deleteAll()
}
