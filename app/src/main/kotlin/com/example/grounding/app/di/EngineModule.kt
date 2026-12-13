package com.example.grounding.app.di

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.example.grounding.app.service.GroundingPlaybackService
import com.example.grounding.core.common.MonotonicClock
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
import com.example.grounding.engine.safety.SafetyGate
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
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
    fun monitor(
        @ApplicationContext context: Context,
    ): AndroidAudioRouteMonitor = AndroidAudioRouteMonitor(context)

    @Provides
    fun audioRouteSource(monitor: AndroidAudioRouteMonitor): AudioRouteSource = monitor

    @Provides
    @Singleton
    fun safetyGate(
        monitor: AndroidAudioRouteMonitor,
        clock: MonotonicClock,
    ): SafetyGate =
        DefaultSafetyGate(monitor, clock, contextProvider = {
            SafetyContext(activeCall = monitor.isCallActive(), otherAudioPlaying = monitor.isSystemMusicActive())
        })

    @Provides
    @Singleton
    fun groundingPlayer(
        @ApplicationContext context: Context,
        monitor: AndroidAudioRouteMonitor,
    ): GroundingPlayer =
        Media3GroundingPlayer(context, monitor) {
            context.startForegroundService(Intent(context, GroundingPlaybackService::class.java))
        }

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
    ): InterventionCoordinator = DefaultInterventionCoordinator(safetyGate, player, haptics, clock)
}
