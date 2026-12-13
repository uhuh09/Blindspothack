package com.example.grounding.engine.safety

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
    val voice: Boolean = false,
)

sealed interface SafetyDecision {
    data class Allow(
        val output: AllowedOutput,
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

class DefaultSafetyGate(
    private val audioRouteSource: AudioRouteSource,
) : SafetyGate {
    override fun evaluate(request: InterventionRequest): SafetyDecision {
        val output = audioRouteSource.route.value
        return when {
            request.initiation == InitiationSource.AUTOMATIC_OFFER ->
                SafetyDecision.Block(
                    BlockReason.AUTOMATION_DISABLED,
                )
            request.profile == GroundingProfile.SILENT -> SafetyDecision.Allow(AllowedOutput.HAPTICS_ONLY)
            output == AudioRoute.NONE -> SafetyDecision.Block(BlockReason.ACTIVE_CALL)
            request.voice && output != AudioRoute.WIRED_HEADPHONES -> SafetyDecision.Block(BlockReason.UNSAFE_ROUTE)
            else -> SafetyDecision.Allow(AllowedOutput.AUDIO)
        }
    }
}
