package com.example.grounding.core.database.entity

import androidx.room.Embedded
import androidx.room.Relation

data class SessionWithFeedbackRow(
    @Embedded val session: GroundingSessionEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "sessionId",
    )
    val feedback: SessionFeedbackEntity?,
)
