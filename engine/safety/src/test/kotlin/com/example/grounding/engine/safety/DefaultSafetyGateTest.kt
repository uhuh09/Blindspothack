package com.example.grounding.engine.safety

import com.example.grounding.core.model.AutomationLevel
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.testing.FakeMonotonicClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

class DefaultSafetyGateTest {
    private val clock = FakeMonotonicClock(currentMs = 10_000L)
    private val routeSource = FakeAudioRouteSource(AudioRoute.WIRED_HEADPHONES)
    private var safetyContext = SafetyContext()

    private fun createGate(config: SafetyPolicyConfig = SafetyPolicyConfig.PROVISIONAL): DefaultSafetyGate =
        DefaultSafetyGate(
            audioRouteSource = routeSource,
            clock = clock,
            contextProvider = { safetyContext },
            config = config,
        )

    @Test
    fun `authorization uses the current media route even if the UI still shows headphones`() {
        val source =
            object : AudioRouteSource {
                override val route = MutableStateFlow(AudioRoute.WIRED_HEADPHONES)

                override fun currentRoute() = AudioRoute.BUILT_IN_SPEAKER
            }
        val decision =
            DefaultSafetyGate(source, clock)
                .evaluate(InterventionRequest(InitiationSource.QUICK_SETTINGS_TILE, GroundingProfile.STANDARD))
        assertEquals(SafetyDecision.Block(BlockReason.UNSAFE_ROUTE), decision)
    }

    @Test
    fun `manual audio allowed on wired headphones`() {
        routeSource.setRoute(AudioRoute.WIRED_HEADPHONES)

        val decision = createGate().evaluate(InterventionRequest(InitiationSource.APP, GroundingProfile.STANDARD))

        assertEquals(SafetyDecision.Allow(AllowedOutput.AUDIO), decision)
    }

    @Test
    fun `manual audio allowed on bluetooth headphones`() {
        routeSource.setRoute(AudioRoute.BLUETOOTH_HEADPHONES)

        val decision =
            createGate().evaluate(InterventionRequest(InitiationSource.QUICK_SETTINGS_TILE, GroundingProfile.STANDARD))

        assertEquals(SafetyDecision.Allow(AllowedOutput.AUDIO), decision)
    }

    @Test
    fun `manual audio blocked on built-in speaker when silent fallback is off`() {
        routeSource.setRoute(AudioRoute.BUILT_IN_SPEAKER)

        val decision = createGate().evaluate(InterventionRequest(InitiationSource.APP, GroundingProfile.STANDARD))

        assertEquals(SafetyDecision.Block(BlockReason.UNSAFE_ROUTE), decision)
    }

    @Test
    fun `manual audio blocked on shared or unknown route when silent fallback is off`() {
        routeSource.setRoute(AudioRoute.SHARED_OR_UNKNOWN)

        val decision = createGate().evaluate(InterventionRequest(InitiationSource.APP, GroundingProfile.STANDARD))

        assertEquals(SafetyDecision.Block(BlockReason.UNSAFE_ROUTE), decision)
    }

    @Test
    fun `manual audio blocked when no output route exists`() {
        routeSource.setRoute(AudioRoute.NONE)

        val decision = createGate().evaluate(InterventionRequest(InitiationSource.APP, GroundingProfile.STANDARD))

        assertEquals(SafetyDecision.Block(BlockReason.UNSAFE_ROUTE), decision)
    }

    @Test
    fun `manual audio falls back to haptics only when silent fallback is enabled`() {
        routeSource.setRoute(AudioRoute.BUILT_IN_SPEAKER)
        safetyContext = SafetyContext(silentFallbackEnabled = true)

        val decision = createGate().evaluate(InterventionRequest(InitiationSource.APP, GroundingProfile.STANDARD))

        assertEquals(SafetyDecision.Allow(AllowedOutput.HAPTICS_ONLY), decision)
    }

    @Test
    fun `manual silent profile allowed without headphones`() {
        routeSource.setRoute(AudioRoute.NONE)

        val decision = createGate().evaluate(InterventionRequest(InitiationSource.APP, GroundingProfile.SILENT))

        assertEquals(SafetyDecision.Allow(AllowedOutput.HAPTICS_ONLY), decision)
    }

    @Test
    fun `manual audio blocked during active call when silent fallback is off`() {
        routeSource.setRoute(AudioRoute.WIRED_HEADPHONES)
        safetyContext = SafetyContext(activeCall = true, silentFallbackEnabled = false)

        val decision = createGate().evaluate(InterventionRequest(InitiationSource.APP, GroundingProfile.STANDARD))

        assertEquals(SafetyDecision.Block(BlockReason.ACTIVE_CALL), decision)
    }

    @Test
    fun `manual silent profile allowed during active call`() {
        routeSource.setRoute(AudioRoute.WIRED_HEADPHONES)
        safetyContext = SafetyContext(activeCall = true)

        val decision = createGate().evaluate(InterventionRequest(InitiationSource.APP, GroundingProfile.SILENT))

        assertEquals(SafetyDecision.Allow(AllowedOutput.HAPTICS_ONLY), decision)
    }

    @Test
    fun `manual start is never blocked by cooldown, daily limit, consent, other audio, or driving`() {
        routeSource.setRoute(AudioRoute.WIRED_HEADPHONES)
        safetyContext =
            SafetyContext(
                monitoringConsented = false,
                automationLevel = AutomationLevel.MANUAL_ONLY,
                otherAudioPlaying = true,
                suspectedDriving = true,
                cooldownUntilMs = clock.nowMs() + 60_000L,
                automaticOffersToday = 99,
            )

        val decision = createGate().evaluate(InterventionRequest(InitiationSource.APP, GroundingProfile.STANDARD))

        assertEquals(SafetyDecision.Allow(AllowedOutput.AUDIO), decision)
    }

    @Test
    fun `automatic offer blocked when consent is missing or withdrawn`() {
        safetyContext =
            SafetyContext(
                monitoringConsented = false,
                automationLevel = AutomationLevel.GENTLE_CHECK_IN,
            )

        val decision =
            createGate().evaluate(InterventionRequest(InitiationSource.AUTOMATIC_OFFER, GroundingProfile.SILENT))

        assertEquals(SafetyDecision.Block(BlockReason.NO_CONSENT), decision)
    }

    @Test
    fun `automatic offer blocked when automation level is manual only`() {
        safetyContext =
            SafetyContext(
                monitoringConsented = true,
                automationLevel = AutomationLevel.MANUAL_ONLY,
            )

        val decision =
            createGate().evaluate(InterventionRequest(InitiationSource.AUTOMATIC_OFFER, GroundingProfile.SILENT))

        assertEquals(SafetyDecision.Block(BlockReason.AUTOMATION_DISABLED), decision)
    }

    @Test
    fun `automatic spoken intervention is always blocked even with experimental ambient enabled`() {
        safetyContext =
            SafetyContext(
                monitoringConsented = true,
                automationLevel = AutomationLevel.AUTOMATIC_AMBIENT,
            )
        val gate = createGate(SafetyPolicyConfig(allowExperimentalAutomaticAmbient = true))

        val decision = gate.evaluate(InterventionRequest(InitiationSource.AUTOMATIC_OFFER, GroundingProfile.STANDARD))

        assertEquals(SafetyDecision.Block(BlockReason.AUTOMATION_DISABLED), decision)
    }

    @Test
    fun `experimental automatic ambient is blocked by default config`() {
        safetyContext =
            SafetyContext(
                monitoringConsented = true,
                automationLevel = AutomationLevel.AUTOMATIC_AMBIENT,
            )

        val decision =
            createGate().evaluate(InterventionRequest(InitiationSource.AUTOMATIC_OFFER, GroundingProfile.AMBIENT))

        assertEquals(SafetyDecision.Block(BlockReason.AUTOMATION_DISABLED), decision)
    }

    @Test
    fun `gentle check-in blocks automatic audio playback`() {
        safetyContext =
            SafetyContext(
                monitoringConsented = true,
                automationLevel = AutomationLevel.GENTLE_CHECK_IN,
            )

        val decision =
            createGate().evaluate(InterventionRequest(InitiationSource.AUTOMATIC_OFFER, GroundingProfile.AMBIENT))

        assertEquals(SafetyDecision.Block(BlockReason.AUTOMATION_DISABLED), decision)
    }

    @Test
    fun `automatic offer blocked during suspected driving`() {
        safetyContext =
            SafetyContext(
                monitoringConsented = true,
                automationLevel = AutomationLevel.GENTLE_CHECK_IN,
                suspectedDriving = true,
            )

        val decision =
            createGate().evaluate(InterventionRequest(InitiationSource.AUTOMATIC_OFFER, GroundingProfile.SILENT))

        assertEquals(SafetyDecision.Block(BlockReason.SUSPECTED_DRIVING), decision)
    }

    @Test
    fun `automatic offer blocked during active call`() {
        safetyContext =
            SafetyContext(
                monitoringConsented = true,
                automationLevel = AutomationLevel.GENTLE_CHECK_IN,
                activeCall = true,
            )

        val decision =
            createGate().evaluate(InterventionRequest(InitiationSource.AUTOMATIC_OFFER, GroundingProfile.SILENT))

        assertEquals(SafetyDecision.Block(BlockReason.ACTIVE_CALL), decision)
    }

    @Test
    fun `automatic offer blocked while other audio is playing`() {
        safetyContext =
            SafetyContext(
                monitoringConsented = true,
                automationLevel = AutomationLevel.GENTLE_CHECK_IN,
                otherAudioPlaying = true,
            )

        val decision =
            createGate().evaluate(InterventionRequest(InitiationSource.AUTOMATIC_OFFER, GroundingProfile.SILENT))

        assertEquals(SafetyDecision.Block(BlockReason.OTHER_AUDIO_PLAYING), decision)
    }

    @Test
    fun `automatic offer blocked during active cooldown and allowed once elapsed`() {
        val cooldownEnd = clock.nowMs() + SafetyPolicyConfig.PROVISIONAL_COOLDOWN_MS
        safetyContext =
            SafetyContext(
                monitoringConsented = true,
                automationLevel = AutomationLevel.GENTLE_CHECK_IN,
                cooldownUntilMs = cooldownEnd,
            )
        val gate = createGate()

        assertEquals(
            SafetyDecision.Block(BlockReason.COOLDOWN),
            gate.evaluate(InterventionRequest(InitiationSource.AUTOMATIC_OFFER, GroundingProfile.SILENT)),
        )

        clock.advanceBy(SafetyPolicyConfig.PROVISIONAL_COOLDOWN_MS)

        assertEquals(
            SafetyDecision.Allow(AllowedOutput.HAPTICS_ONLY),
            gate.evaluate(InterventionRequest(InitiationSource.AUTOMATIC_OFFER, GroundingProfile.SILENT)),
        )
    }

    @Test
    fun `automatic offer blocked when daily limit is reached`() {
        safetyContext =
            SafetyContext(
                monitoringConsented = true,
                automationLevel = AutomationLevel.GENTLE_CHECK_IN,
                automaticOffersToday = SafetyPolicyConfig.PROVISIONAL_MAX_AUTOMATIC_OFFERS_PER_DAY,
            )

        val decision =
            createGate().evaluate(InterventionRequest(InitiationSource.AUTOMATIC_OFFER, GroundingProfile.SILENT))

        assertEquals(SafetyDecision.Block(BlockReason.DAILY_LIMIT), decision)
    }

    @Test
    fun `automatic ambient non-spoken allowed when explicitly enabled on private headphones`() {
        routeSource.setRoute(AudioRoute.WIRED_HEADPHONES)
        safetyContext =
            SafetyContext(
                monitoringConsented = true,
                automationLevel = AutomationLevel.AUTOMATIC_AMBIENT,
            )
        val gate = createGate(SafetyPolicyConfig(allowExperimentalAutomaticAmbient = true))

        val decision = gate.evaluate(InterventionRequest(InitiationSource.AUTOMATIC_OFFER, GroundingProfile.AMBIENT))

        assertEquals(SafetyDecision.Allow(AllowedOutput.AUDIO), decision)
    }

    @Test
    fun `automatic ambient non-spoken blocked on speaker when silent fallback is off`() {
        routeSource.setRoute(AudioRoute.BUILT_IN_SPEAKER)
        safetyContext =
            SafetyContext(
                monitoringConsented = true,
                automationLevel = AutomationLevel.AUTOMATIC_AMBIENT,
            )
        val gate = createGate(SafetyPolicyConfig(allowExperimentalAutomaticAmbient = true))

        val decision = gate.evaluate(InterventionRequest(InitiationSource.AUTOMATIC_OFFER, GroundingProfile.AMBIENT))

        assertEquals(SafetyDecision.Block(BlockReason.UNSAFE_ROUTE), decision)
    }
}

private class FakeAudioRouteSource(
    initial: AudioRoute,
) : AudioRouteSource {
    private val _route = MutableStateFlow(initial)
    override val route: StateFlow<AudioRoute> = _route

    fun setRoute(route: AudioRoute) {
        _route.value = route
    }
}
