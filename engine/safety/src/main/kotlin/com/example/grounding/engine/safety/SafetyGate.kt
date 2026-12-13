package com.example.grounding.engine.safety

import com.example.grounding.core.common.MonotonicClock
import com.example.grounding.core.model.AutomationLevel
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource

/**
 * Independent check that every intervention passes before anything plays
 * (architecture spec §4, §11). The detector and UI never bypass it.
 * Invariants are listed in docs/safety-and-privacy.md.
 */
interface SafetyGate {
    fun evaluate(request: InterventionRequest): SafetyDecision
}

data class InterventionRequest(
    val initiation: InitiationSource,
    val profile: GroundingProfile,
    val manualChimes: Boolean = false,
    val voiceConnection: Long? = null,
)

sealed interface SafetyDecision {
    data class Allow(
        val output: AllowedOutput,
        /** Snapshot approved for audio. Haptics have no audio output. */
        val audioConnection: AudioConnection? = null,
    ) : SafetyDecision

    data class Block(
        val reason: BlockReason,
    ) : SafetyDecision
}

enum class AllowedOutput {
    AUDIO,
    HAPTICS_ONLY,
}

enum class BlockReason {
    NO_CONSENT,
    AUTOMATION_DISABLED,
    COOLDOWN,
    DAILY_LIMIT,
    UNSAFE_ROUTE,
    ACTIVE_CALL,
    OTHER_AUDIO_PLAYING,
    SUSPECTED_DRIVING,
}

/**
 * Snapshot of runtime safety conditions evaluated by [DefaultSafetyGate].
 * Defaults intentionally resolve toward not playing and not automating (docs/conventions.md).
 */
data class SafetyContext(
    val monitoringConsented: Boolean = false,
    val automationLevel: AutomationLevel = AutomationLevel.MANUAL_ONLY,
    val activeCall: Boolean = false,
    val otherAudioPlaying: Boolean = false,
    val suspectedDriving: Boolean = false,
    val silentFallbackEnabled: Boolean = false,
    val cooldownUntilMs: Long? = null,
    val automaticOffersToday: Int = 0,
)

fun interface SafetyContextProvider {
    fun currentContext(): SafetyContext
}

/**
 * Provisional safety limits (architecture spec §11, docs/safety-and-privacy.md #10).
 * These values are illustrative defaults, not clinically validated thresholds.
 */
data class SafetyPolicyConfig(
    /** Provisional 30-minute cooldown for automatic offers (architecture spec §11). */
    val cooldownDurationMs: Long = PROVISIONAL_COOLDOWN_MS,
    /** Provisional daily cap on automatic offers; configurable once phase 4 ships (architecture spec §11). */
    val maxAutomaticOffersPerDay: Int = PROVISIONAL_MAX_AUTOMATIC_OFFERS_PER_DAY,
    /**
     * Keeps [AutomationLevel.AUTOMATIC_AMBIENT] unreachable until validation (roadmap phase 4+,
     * docs/safety-and-privacy.md #3).
     */
    val allowExperimentalAutomaticAmbient: Boolean = false,
) {
    init {
        require(cooldownDurationMs >= 0L) { "cooldownDurationMs must be non-negative" }
        require(maxAutomaticOffersPerDay >= 0) { "maxAutomaticOffersPerDay must be non-negative" }
    }

    companion object {
        const val PROVISIONAL_COOLDOWN_MS: Long = 30L * 60L * 1_000L
        const val PROVISIONAL_MAX_AUTOMATIC_OFFERS_PER_DAY: Int = 3

        val PROVISIONAL = SafetyPolicyConfig()
    }
}

/** Whether a profile includes spoken prompts (architecture spec §8, docs/safety-and-privacy.md #4, #14). */
fun GroundingProfile.containsSpokenContent(): Boolean =
    when (this) {
        GroundingProfile.STANDARD,
        GroundingProfile.QUICK,
        GroundingProfile.GENTLE,
        GroundingProfile.EXTERNAL_FOCUS,
        -> true

        GroundingProfile.VOICE_FREE,
        GroundingProfile.AMBIENT,
        GroundingProfile.SILENT,
        -> false
    }

class DefaultSafetyGate(
    private val audioRouteSource: AudioRouteSource,
    private val clock: MonotonicClock,
    private val contextProvider: SafetyContextProvider = SafetyContextProvider { SafetyContext() },
    private val config: SafetyPolicyConfig = SafetyPolicyConfig.PROVISIONAL,
) : SafetyGate {
    override fun evaluate(request: InterventionRequest): SafetyDecision {
        val context = contextProvider.currentContext()
        if (request.initiation == InitiationSource.AUTOMATIC_OFFER) {
            evaluateAutomaticGuards(request, context)?.let { return it }
        }

        if (request.profile == GroundingProfile.SILENT) {
            return SafetyDecision.Allow(AllowedOutput.HAPTICS_ONLY)
        }

        if (context.activeCall) {
            return if (context.silentFallbackEnabled) {
                SafetyDecision.Allow(AllowedOutput.HAPTICS_ONLY)
            } else {
                SafetyDecision.Block(BlockReason.ACTIVE_CALL)
            }
        }

        val connection = audioRouteSource.currentConnection()
        if (request.voiceConnection != null && request.voiceConnection != connection.privateRevision) {
            return SafetyDecision.Block(BlockReason.UNSAFE_ROUTE)
        }
        val route = connection.route
        // A user can play Cove’s nonverbal score through the built-in speaker.
        // Never extend that exception to speech, unknown outputs or automated requests.
        val speakerChimes =
            request.manualChimes &&
                request.profile == GroundingProfile.VOICE_FREE &&
                request.initiation != InitiationSource.AUTOMATIC_OFFER &&
                route == AudioRoute.BUILT_IN_SPEAKER
        return if (route.isPrivateHeadphones || speakerChimes) {
            SafetyDecision.Allow(AllowedOutput.AUDIO, connection)
        } else if (context.silentFallbackEnabled) {
            SafetyDecision.Allow(AllowedOutput.HAPTICS_ONLY)
        } else {
            SafetyDecision.Block(BlockReason.UNSAFE_ROUTE)
        }
    }

    private fun evaluateAutomaticGuards(
        request: InterventionRequest,
        context: SafetyContext,
    ): SafetyDecision.Block? {
        if (!context.monitoringConsented) {
            return SafetyDecision.Block(BlockReason.NO_CONSENT)
        }
        when (context.automationLevel) {
            AutomationLevel.MANUAL_ONLY -> return SafetyDecision.Block(BlockReason.AUTOMATION_DISABLED)
            AutomationLevel.GENTLE_CHECK_IN -> {
                if (request.profile != GroundingProfile.SILENT) {
                    return SafetyDecision.Block(BlockReason.AUTOMATION_DISABLED)
                }
            }
            AutomationLevel.AUTOMATIC_AMBIENT -> {
                if (!config.allowExperimentalAutomaticAmbient || request.profile.containsSpokenContent()) {
                    return SafetyDecision.Block(BlockReason.AUTOMATION_DISABLED)
                }
            }
        }
        if (context.suspectedDriving) {
            return SafetyDecision.Block(BlockReason.SUSPECTED_DRIVING)
        }
        if (context.activeCall) {
            return SafetyDecision.Block(BlockReason.ACTIVE_CALL)
        }
        if (context.otherAudioPlaying) {
            return SafetyDecision.Block(BlockReason.OTHER_AUDIO_PLAYING)
        }
        val cooldownUntilMs = context.cooldownUntilMs
        if (cooldownUntilMs != null && clock.nowMs() < cooldownUntilMs) {
            return SafetyDecision.Block(BlockReason.COOLDOWN)
        }
        if (context.automaticOffersToday >= config.maxAutomaticOffersPerDay) {
            return SafetyDecision.Block(BlockReason.DAILY_LIMIT)
        }
        return null
    }
}
