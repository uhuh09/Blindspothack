package com.example.grounding.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.grounding.core.database.entity.SessionFeedbackEntity

@Dao
interface SessionFeedbackDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(feedback: SessionFeedbackEntity)

    @Query("DELETE FROM session_feedback")
    suspend fun deleteAll()
}
