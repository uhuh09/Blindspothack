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
)

sealed interface SafetyDecision {
    data class Allow(val output: AllowedOutput) : SafetyDecision

    data class Block(val reason: BlockReason) : SafetyDecision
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
    override fun evaluate(request: InterventionRequest): SafetyDecision =
        TODO("Roadmap phase 1: route, consent, call and cooldown checks")
}
