package com.example.grounding.feature.home

import app.cash.turbine.test
import com.example.grounding.core.model.AutomationLevel
import com.example.grounding.core.model.GroundingPhase
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.UserPreferences
import com.example.grounding.core.preferences.UserPreferencesRepository
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import com.example.grounding.engine.safety.AllowedOutput
import com.example.grounding.engine.safety.AudioRoute
import com.example.grounding.engine.safety.AudioRouteSource
import com.example.grounding.engine.safety.BlockReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `maps coordinator state, audio route, block reason, and preferences into HomeUiState`() =
        runTest(testDispatcher) {
            val coordinator = FakeHomeCoordinator()
            val routeSource = FakeHomeRouteSource(AudioRoute.BUILT_IN_SPEAKER)
            val prefsRepo = FakeHomePreferencesRepository()
            val viewModel = HomeViewModel(coordinator, routeSource, prefsRepo)

            viewModel.uiState.test {
                // Initial default state
                awaitItem()

                val speakerState = awaitItem()
                assertFalse(speakerState.sessionActive)
                assertEquals(AudioRoute.BUILT_IN_SPEAKER, speakerState.audioRoute)
                assertEquals(GroundingProfile.STANDARD, speakerState.selectedProfile)

                prefsRepo.state.value =
                    UserPreferences(defaultProfile = GroundingProfile.GENTLE, silentFallbackEnabled = true)
                val updatedPrefsState = awaitItem()
                assertEquals(GroundingProfile.GENTLE, updatedPrefsState.selectedProfile)
                assertTrue(updatedPrefsState.silentFallbackEnabled)

                coordinator.lastBlockReason.value = BlockReason.UNSAFE_ROUTE
                assertEquals(BlockReason.UNSAFE_ROUTE, awaitItem().blockedReason)

                routeSource.route.value = AudioRoute.WIRED_HEADPHONES
                coordinator.lastBlockReason.value = null
                coordinator.state.value =
                    InterventionState.Active("s-1", GroundingProfile.GENTLE, GroundingPhase.ARRIVAL)
                testScheduler.runCurrent()
                val activeState = expectMostRecentItem()
                assertTrue(activeState.sessionActive)
                assertEquals(AudioRoute.WIRED_HEADPHONES, activeState.audioRoute)
            }
        }

    @Test
    fun `persists profile selection and starts selected profile on GroundMeClicked`() =
        runTest(testDispatcher) {
            val coordinator = FakeHomeCoordinator()
            val prefsRepo = FakeHomePreferencesRepository()
            val viewModel = HomeViewModel(coordinator, FakeHomeRouteSource(AudioRoute.WIRED_HEADPHONES), prefsRepo)

            viewModel.uiState.test {
                awaitItem()
                viewModel.onAction(HomeAction.ProfileSelected(GroundingProfile.VOICE_FREE))
                advanceUntilIdle()
                assertEquals(GroundingProfile.VOICE_FREE, expectMostRecentItem().selectedProfile)

                viewModel.onAction(HomeAction.GroundMeClicked)
                viewModel.onAction(HomeAction.SilentGroundingClicked)
                viewModel.onAction(HomeAction.DismissNoticeClicked)
            }

            assertEquals(
                listOf(
                    InterventionEvent.ManualStart(GroundingProfile.VOICE_FREE, InitiationSource.APP),
                    InterventionEvent.ManualStart(GroundingProfile.SILENT, InitiationSource.APP),
                    InterventionEvent.ClearBlockReason,
                ),
                coordinator.events,
            )
        }
}

private class FakeHomeCoordinator : InterventionCoordinator {
    override val state = MutableStateFlow<InterventionState>(InterventionState.Idle)
    override val activeOutput = MutableStateFlow<AllowedOutput?>(null)
    override val lastBlockReason = MutableStateFlow<BlockReason?>(null)
    val events = mutableListOf<InterventionEvent>()

    override fun dispatch(event: InterventionEvent) {
        events += event
    }
}

private class FakeHomeRouteSource(
    initial: AudioRoute,
) : AudioRouteSource {
    override val route: MutableStateFlow<AudioRoute> = MutableStateFlow(initial)
}

private class FakeHomePreferencesRepository : UserPreferencesRepository {
    val state = MutableStateFlow(UserPreferences())
    override val preferences: Flow<UserPreferences> = state
    override val automationLevel: Flow<AutomationLevel> = state.map { it.automationLevel }

    override suspend fun setDefaultProfile(profile: GroundingProfile) {
        state.value = state.value.copy(defaultProfile = profile)
    }

    override suspend fun setAutomationLevel(level: AutomationLevel) {
        state.value = state.value.copy(automationLevel = level)
    }

    override suspend fun setSilentFallbackEnabled(enabled: Boolean) {
        state.value = state.value.copy(silentFallbackEnabled = enabled)
    }

    override suspend fun setInitialAudioGain(gain: Float) {
        state.value = state.value.copy(initialAudioGain = gain)
    }

    override suspend fun setHistoryEnabled(enabled: Boolean) {
        state.value = state.value.copy(historyEnabled = enabled)
    }

    override suspend fun resetToSafeDefaults() {
        state.value = UserPreferences()
    }
}
