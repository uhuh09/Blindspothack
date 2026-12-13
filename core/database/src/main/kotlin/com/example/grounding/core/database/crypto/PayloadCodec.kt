package com.example.grounding.core.database.crypto

import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.SafetyEventKind
import com.example.grounding.core.model.SessionEndReason
import com.example.grounding.core.model.SessionOutcome
import com.example.grounding.core.model.TriggerRelevance
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

internal data class SessionPayload(
    val endedAtEpochMs: Long?,
    val profile: GroundingProfile,
    val initiationSource: InitiationSource,
    val usedHapticsOnly: Boolean,
    val endReason: SessionEndReason?,
)

internal data class FeedbackPayload(
    val outcome: SessionOutcome,
    val triggerRelevance: TriggerRelevance,
)

internal data class SafetyEventPayload(
    val kind: SafetyEventKind,
    val profile: GroundingProfile,
    val initiationSource: InitiationSource,
    val reasonCode: String,
)

/**
 * Deterministic, reflection-free binary codec for sensitive payloads before encryption.
 */
internal object PayloadCodec {
    private const val PAYLOAD_VERSION_V1: Byte = 1

    fun encodeSession(payload: SessionPayload): ByteArray {
        val baos = ByteArrayOutputStream()
        DataOutputStream(baos).use { out ->
            out.writeByte(PAYLOAD_VERSION_V1.toInt())
            out.writeBoolean(payload.endedAtEpochMs != null)
            if (payload.endedAtEpochMs != null) {
                out.writeLong(payload.endedAtEpochMs)
            }
            out.writeUTF(payload.profile.name)
            out.writeUTF(payload.initiationSource.name)
            out.writeBoolean(payload.usedHapticsOnly)
            out.writeBoolean(payload.endReason != null)
            if (payload.endReason != null) {
                out.writeUTF(payload.endReason.name)
            }
        }
        return baos.toByteArray()
    }

    fun decodeSession(bytes: ByteArray): SessionPayload =
        try {
            DataInputStream(ByteArrayInputStream(bytes)).use { input ->
                val version = input.readByte()
                if (version != PAYLOAD_VERSION_V1) {
                    throw FieldDecryptionException("Unsupported session payload version: $version")
                }
                val hasEnded = input.readBoolean()
                val endedAt = if (hasEnded) input.readLong() else null
                val profile = GroundingProfile.valueOf(input.readUTF())
                val initiationSource = InitiationSource.valueOf(input.readUTF())
                val usedHapticsOnly = input.readBoolean()
                val hasEndReason = input.readBoolean()
                val endReason = if (hasEndReason) SessionEndReason.valueOf(input.readUTF()) else null
                SessionPayload(
                    endedAtEpochMs = endedAt,
                    profile = profile,
                    initiationSource = initiationSource,
                    usedHapticsOnly = usedHapticsOnly,
                    endReason = endReason,
                )
            }
        } catch (e: IOException) {
            throw FieldDecryptionException("Malformed session payload", e)
        } catch (e: IllegalArgumentException) {
            throw FieldDecryptionException("Unknown enum value in session payload", e)
        }

    fun encodeFeedback(payload: FeedbackPayload): ByteArray {
        val baos = ByteArrayOutputStream()
        DataOutputStream(baos).use { out ->
            out.writeByte(PAYLOAD_VERSION_V1.toInt())
            out.writeUTF(payload.outcome.name)
            out.writeUTF(payload.triggerRelevance.name)
        }
        return baos.toByteArray()
    }

    fun decodeFeedback(bytes: ByteArray): FeedbackPayload =
        try {
            DataInputStream(ByteArrayInputStream(bytes)).use { input ->
                val version = input.readByte()
                if (version != PAYLOAD_VERSION_V1) {
                    throw FieldDecryptionException("Unsupported feedback payload version: $version")
                }
                val outcome = SessionOutcome.valueOf(input.readUTF())
                val relevance = TriggerRelevance.valueOf(input.readUTF())
                FeedbackPayload(outcome = outcome, triggerRelevance = relevance)
            }
        } catch (e: IOException) {
            throw FieldDecryptionException("Malformed feedback payload", e)
        } catch (e: IllegalArgumentException) {
            throw FieldDecryptionException("Unknown enum value in feedback payload", e)
        }

    fun encodeSafetyEvent(payload: SafetyEventPayload): ByteArray {
        val baos = ByteArrayOutputStream()
        DataOutputStream(baos).use { out ->
            out.writeByte(PAYLOAD_VERSION_V1.toInt())
            out.writeUTF(payload.kind.name)
            out.writeUTF(payload.profile.name)
            out.writeUTF(payload.initiationSource.name)
            out.writeUTF(payload.reasonCode)
        }
        return baos.toByteArray()
    }

    fun decodeSafetyEvent(bytes: ByteArray): SafetyEventPayload =
        try {
            DataInputStream(ByteArrayInputStream(bytes)).use { input ->
                val version = input.readByte()
                if (version != PAYLOAD_VERSION_V1) {
                    throw FieldDecryptionException("Unsupported safety event payload version: $version")
                }
                val kind = SafetyEventKind.valueOf(input.readUTF())
                val profile = GroundingProfile.valueOf(input.readUTF())
                val initiationSource = InitiationSource.valueOf(input.readUTF())
                val reasonCode = input.readUTF()
                SafetyEventPayload(
                    kind = kind,
                    profile = profile,
                    initiationSource = initiationSource,
                    reasonCode = reasonCode,
                )
            }
        } catch (e: IOException) {
            throw FieldDecryptionException("Malformed safety event payload", e)
        } catch (e: IllegalArgumentException) {
            throw FieldDecryptionException("Unknown enum value in safety event payload", e)
        }
}
