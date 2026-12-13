package com.example.grounding.feature.home

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.grounding.core.model.Anchor
import com.example.grounding.core.model.CovePlan
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.SoundMode
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import com.example.grounding.engine.safety.AudioConnectionTracker
import com.example.grounding.engine.safety.AudioRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Real Android preferences and ViewModel dispatch, with synthetic routes and no audio output. */
@RunWith(AndroidJUnit4::class)
class HomeVoiceTest {
    private val testContext = InstrumentationRegistry.getInstrumentation().context
    private val file = "home-voice-test"
    private val preferences = testContext.getSharedPreferences(file, Context.MODE_PRIVATE)
    private val context =
        object : ContextWrapper(testContext) {
            override fun getSharedPreferences(
                name: String,
                mode: Int,
            ): SharedPreferences = preferences
        }
    private val routes = AudioConnectionTracker()
    private val starts = mutableListOf<InterventionEvent.ManualStart>()
    private val coordinator =
        object : InterventionCoordinator {
            override val state = MutableStateFlow<InterventionState>(InterventionState.Idle)
            override val playbackRevisions = MutableStateFlow(0L)

            override fun dispatch(event: InterventionEvent) {
                starts.add(event as InterventionEvent.ManualStart)
                playbackRevisions.value = starts.size.toLong()
            }
        }

    @After
    fun cleanUp() {
        testContext.deleteSharedPreferences(file)
    }

    private fun withHome(block: suspend HomeViewModel.() -> Unit) =
        runBlocking(Dispatchers.Main) {
            val home = HomeViewModel(coordinator, routes, context)
            try {
                withTimeout(5000) { home.block() }
            } finally {
                home.viewModelScope.cancel()
            }
        }

    @Test
    fun invalidSavedOptionsStaySilentOnTileStartWithoutRewritingTheFile() {
        preferences
            .edit()
            .putString("mode", "OLD_MODE")
            .putInt("length", 30)
            .putFloat("gain", 0.25f)
            .putInt("anchor", 9)
            .putBoolean("voice", true)
            .apply()
        val original = preferences.all
        withHome {
            onAction(HomeAction.Tile)
            val plan = starts.single().plan
            assertEquals(SoundMode.SILENT, plan.mode)
            assertEquals(30, plan.duration)
            assertFalse(plan.voice)
            assertEquals(original, preferences.all)
        }
    }

    @Test
    fun speakerCannotBeConfirmedEvenWithItsCurrentRevision() {
        val speaker = routes.update(AudioRoute.BUILT_IN_SPEAKER, setOf(6))
        withHome {
            onAction(HomeAction.ConfirmVoice(speaker.revision, uiState.value.voiceRevision))
            onAction(HomeAction.Start)
            assertFalse(starts.single().plan.voice)
        }
    }

    @Test
    fun aDelayedConfirmationOrEditCannotAuthorizeReplacementHeadphones() {
        val original = routes.update(AudioRoute.WIRED_HEADPHONES, setOf(4))
        withHome {
            onAction(HomeAction.ConfirmVoice(original.revision, uiState.value.voiceRevision))
            val oldPlan = uiState.first { it.plan.voice }.plan
            val replacement = routes.update(AudioRoute.WIRED_HEADPHONES, setOf(9))
            uiState.first { it.privateConnection == replacement.revision && !it.plan.voice }
            onAction(HomeAction.ConfirmVoice(original.revision, uiState.value.voiceRevision))
            onAction(HomeAction.Change { it.copy(duration = 30, voiceConnection = oldPlan.voiceConnection) })
            onAction(HomeAction.Tile)
            assertEquals(InitiationSource.QUICK_SETTINGS_TILE, starts.single().source)
            assertEquals(30, starts.single().plan.duration)
            assertFalse(starts.single().plan.voice)
            onAction(HomeAction.ConfirmVoice(replacement.revision, uiState.value.voiceRevision))
            onAction(HomeAction.Start)
            assertEquals(replacement.revision, starts.last().plan.voiceConnection)
        }
    }

    @Test
    fun confirmationIsNeverRestoredFromPreferences() {
        val original = routes.update(AudioRoute.BLUETOOTH_HEADPHONES, setOf(7))
        withHome {
            onAction(HomeAction.ConfirmVoice(original.revision, uiState.value.voiceRevision))
            uiState.first { it.plan.voice }
            onAction(HomeAction.Change { it.copy(duration = 180) })
            onAction(HomeAction.Start)
            assertTrue(starts.single().plan.voice)
            assertEquals(setOf("length", "mode", "anchor", "gain", "taps"), preferences.all.keys)
        }
        withHome {
            onAction(HomeAction.Tile)
            assertEquals(180, starts.last().plan.duration)
            assertFalse(starts.last().plan.voice)
        }
    }

    @Test
    fun oneTapUsesTheLatestLocalChoicesAfterReopening() {
        val headphones = routes.update(AudioRoute.WIRED_HEADPHONES, setOf(4))
        val selections =
            listOf(
                CovePlan(duration = 30, mode = SoundMode.CENTERED, anchor = Anchor.COLOR, taps = true, gain = 0.17f),
                CovePlan(duration = 180, mode = SoundMode.SILENT, anchor = Anchor.FEET, taps = false, gain = 0.62f),
                CovePlan(duration = 30, mode = SoundMode.SPATIAL, anchor = Anchor.COLOR, taps = true, gain = 0.44f),
                CovePlan(duration = 180, mode = SoundMode.TAPS, anchor = Anchor.FEET, taps = false, gain = 0.29f),
            )
        for (chosen in selections) {
            withHome {
                onAction(HomeAction.Change { chosen })
                if (chosen.audible) {
                    onAction(HomeAction.ConfirmVoice(headphones.revision, uiState.value.voiceRevision))
                    uiState.first { it.plan.voice }
                    // Saving preferences while voice is confirmed must leave consent in memory.
                    onAction(HomeAction.Change { it })
                }
                assertTrue(starts.isEmpty())
            }
            assertEquals(
                mapOf(
                    "length" to chosen.duration,
                    "mode" to chosen.mode.name,
                    "anchor" to chosen.anchor.name,
                    "gain" to chosen.gain,
                    "taps" to chosen.taps,
                ),
                preferences.all,
            )
            withHome {
                val restored = uiState.first { it.privateConnection == headphones.revision }
                assertEquals(chosen, restored.plan)
                assertTrue(starts.isEmpty())
                onAction(HomeAction.Start)
                val start = starts.single()
                assertEquals(chosen, start.plan)
                assertEquals(InitiationSource.APP, start.source)
                assertFalse(start.plan.voice)
            }
            starts.clear()
        }
    }

    @Test
    fun reconnectingTheSameHeadphonesCannotReenableVoice() {
        val original = routes.update(AudioRoute.WIRED_HEADPHONES, setOf(4))
        withHome {
            onAction(HomeAction.ConfirmVoice(original.revision, uiState.value.voiceRevision))
            uiState.first { it.plan.voice }
            routes.removed(listOf(4))
            val reconnected = routes.update(AudioRoute.WIRED_HEADPHONES, setOf(4))
            uiState.first { it.privateConnection == reconnected.revision && !it.plan.voice }
            assertTrue(starts.isEmpty())
            onAction(HomeAction.Start)
            assertFalse(starts.single().plan.voice)
        }
    }
}
