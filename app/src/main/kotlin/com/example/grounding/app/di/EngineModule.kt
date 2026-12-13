package com.example.grounding.app.di

import android.content.Context
import android.os.SystemClock
import com.example.grounding.app.service.PreferencesRuntimeCache
import com.example.grounding.app.service.SessionHistoryRecorder
import com.example.grounding.core.common.MonotonicClock
import com.example.grounding.core.model.AutomationLevel
import com.example.grounding.engine.audio.AndroidAudioRouteMonitor
import com.example.grounding.engine.audio.Media3GroundingPlayer
import com.example.grounding.engine.haptics.VibratorHapticPlayer
import com.example.grounding.engine.intervention.DefaultInterventionCoordinator
import com.example.grounding.engine.intervention.GroundingPlayer
import com.example.grounding.engine.intervention.HapticPlayer
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.safety.AudioRouteSource
import com.example.grounding.engine.safety.DefaultSafetyGate
import com.example.grounding.engine.safety.SafetyContext
import com.example.grounding.engine.safety.SafetyContextProvider
import com.example.grounding.engine.safety.SafetyGate
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.UUID
import javax.inject.Singleton

/**
 * Composition root for the engine. Pure engine modules carry no DI annotations;
 * this is the only place they are wired to their Android implementations.
 */
@Module
@InstallIn(SingletonComponent::class)
object EngineModule {
    @Provides
    @Singleton
    fun monotonicClock(): MonotonicClock = MonotonicClock { SystemClock.elapsedRealtime() }

    @Provides
    @Singleton
    fun androidAudioRouteMonitor(
        @ApplicationContext context: Context,
    ): AndroidAudioRouteMonitor = AndroidAudioRouteMonitor(context)

    @Provides
    @Singleton
    fun audioRouteSource(monitor: AndroidAudioRouteMonitor): AudioRouteSource = monitor

    @Provides
    @Singleton
    fun media3GroundingPlayer(
        @ApplicationContext context: Context,
        routeMonitor: AndroidAudioRouteMonitor,
    ): Media3GroundingPlayer = Media3GroundingPlayer(context, routeMonitor)

    @Provides
    @Singleton
    fun groundingPlayer(player: Media3GroundingPlayer): GroundingPlayer = player

    @Provides
    @Singleton
    fun safetyContextProvider(
        audioRouteMonitor: AndroidAudioRouteMonitor,
        media3Player: Media3GroundingPlayer,
        preferencesCache: PreferencesRuntimeCache,
    ): SafetyContextProvider =
        SafetyContextProvider {
            val prefs = preferencesCache.currentPreferences
            SafetyContext(
                // Phase 2 remains manual-only; Guardian monitoring begins in Phase 3/4 (rule #3).
                monitoringConsented = false,
                automationLevel = AutomationLevel.MANUAL_ONLY,
                activeCall = audioRouteMonitor.isCallActive(),
                otherAudioPlaying = audioRouteMonitor.isSystemMusicActive() && !media3Player.isPlaying,
                suspectedDriving = false,
                silentFallbackEnabled = prefs.silentFallbackEnabled,
            )
        }

    @Provides
    @Singleton
    fun safetyGate(
        audioRouteSource: AudioRouteSource,
        clock: MonotonicClock,
        contextProvider: SafetyContextProvider,
    ): SafetyGate = DefaultSafetyGate(audioRouteSource, clock, contextProvider)

    @Provides
    @Singleton
    fun hapticPlayer(
        @ApplicationContext context: Context,
    ): HapticPlayer = VibratorHapticPlayer(context)

    @Provides
    @Singleton
    fun interventionCoordinator(
        safetyGate: SafetyGate,
        player: GroundingPlayer,
        haptics: HapticPlayer,
        clock: MonotonicClock,
        preferencesCache: PreferencesRuntimeCache,
        historyRecorder: SessionHistoryRecorder,
    ): InterventionCoordinator =
        DefaultInterventionCoordinator(
            safetyGate = safetyGate,
            player = player,
            haptics = haptics,
            clock = clock,
            defaultOfferProfileProvider = { preferencesCache.currentPreferences.defaultProfile },
            sessionIdGenerator = { UUID.randomUUID().toString() },
            observer = historyRecorder,
        )
}
