package com.example.grounding.core.database

import com.example.grounding.core.model.SafetyEventRecord
import com.example.grounding.core.model.SessionWithFeedback

/**
 * Formats local history into a portable JSON document strictly for explicit,
 * user-initiated export (architecture spec §14, docs/safety-and-privacy.md #26).
 */
object HistoryExporter {
    private const val SCHEMA_VERSION = 1

    fun toJson(
        exportedAtEpochMs: Long,
        sessions: List<SessionWithFeedback>,
        safetyEvents: List<SafetyEventRecord>,
    ): String =
        buildString {
            appendLine("{")
            appendLine("  \"schemaVersion\": $SCHEMA_VERSION,")
            appendLine("  \"exportedAtEpochMs\": $exportedAtEpochMs,")
            appendLine("  \"sessions\": [")
            sessions.forEachIndexed { index, item ->
                val session = item.session
                val feedback = item.feedback
                appendLine("    {")
                appendLine("      \"id\": ${quote(session.id)},")
                appendLine("      \"startedAtEpochMs\": ${session.startedAtEpochMs},")
                appendLine("      \"endedAtEpochMs\": ${session.endedAtEpochMs ?: "null"},")
                appendLine("      \"profile\": ${quote(session.profile.name)},")
                appendLine("      \"initiationSource\": ${quote(session.initiationSource.name)},")
                appendLine("      \"usedHapticsOnly\": ${session.usedHapticsOnly},")
                appendLine("      \"endReason\": ${session.endReason?.name?.let(::quote) ?: "null"},")
                if (feedback != null) {
                    appendLine("      \"feedback\": {")
                    appendLine("        \"recordedAtEpochMs\": ${feedback.recordedAtEpochMs},")
                    appendLine("        \"outcome\": ${quote(feedback.outcome.name)},")
                    appendLine("        \"triggerRelevance\": ${quote(feedback.triggerRelevance.name)}")
                    appendLine("      }")
                } else {
                    appendLine("      \"feedback\": null")
                }
                append("    }")
                if (index < sessions.lastIndex) append(",")
                appendLine()
            }
            appendLine("  ],")
            appendLine("  \"safetyEvents\": [")
            safetyEvents.forEachIndexed { index, event ->
                appendLine("    {")
                appendLine("      \"id\": ${quote(event.id)},")
                appendLine("      \"recordedAtEpochMs\": ${event.recordedAtEpochMs},")
                appendLine("      \"kind\": ${quote(event.kind.name)},")
                appendLine("      \"profile\": ${quote(event.profile.name)},")
                appendLine("      \"initiationSource\": ${quote(event.initiationSource.name)},")
                appendLine("      \"reasonCode\": ${quote(event.reasonCode)}")
                append("    }")
                if (index < safetyEvents.lastIndex) append(",")
                appendLine()
            }
            appendLine("  ]")
            append("}")
        }

    private fun quote(value: String): String =
        buildString {
            append('"')
            for (ch in value) {
                when (ch) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> {
                        if (ch.code < 0x20) {
                            append("\\u%04x".format(ch.code))
                        } else {
                            append(ch)
                        }
                    }
                }
            }
            append('"')
        }
}
