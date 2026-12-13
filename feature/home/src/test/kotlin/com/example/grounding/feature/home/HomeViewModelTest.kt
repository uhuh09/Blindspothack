package com.example.grounding.feature.home

import app.cash.turbine.test
import com.example.grounding.core.model.GroundingPhase
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import com.example.grounding.engine.safety.AllowedOutput
import com.example.grounding.engine.safety.AudioRoute
import com.example.grounding.engine.safety.AudioRouteSource
import com.example.grounding.engine.safety.BlockReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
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
    fun `maps coordinator state, audio route, and block reason into HomeUiState`() =
        runTest(testDispatcher) {
            val coordinator = FakeHomeCoordinator()
            val routeSource = FakeHomeRouteSource(AudioRoute.BUILT_IN_SPEAKER)
            val viewModel = HomeViewModel(coordinator, routeSource)

            viewModel.uiState.test {
                // Initial default state
                awaitItem()

                val speakerState = awaitItem()
                assertFalse(speakerState.sessionActive)
                assertEquals(AudioRoute.BUILT_IN_SPEAKER, speakerState.audioRoute)

                coordinator.lastBlockReason.value = BlockReason.UNSAFE_ROUTE
                assertEquals(BlockReason.UNSAFE_ROUTE, awaitItem().blockedReason)

                routeSource.route.value = AudioRoute.WIRED_HEADPHONES
                coordinator.lastBlockReason.value = null
                coordinator.state.value =
                    InterventionState.Active("s-1", GroundingProfile.STANDARD, GroundingPhase.ARRIVAL)
                testScheduler.runCurrent()
                val activeState = expectMostRecentItem()
                assertTrue(activeState.sessionActive)
                assertEquals(AudioRoute.WIRED_HEADPHONES, activeState.audioRoute)
            }
        }

    @Test
    fun `dispatches manual start and silent grounding events`() {
        val coordinator = FakeHomeCoordinator()
        val viewModel = HomeViewModel(coordinator, FakeHomeRouteSource(AudioRoute.WIRED_HEADPHONES))

        viewModel.onAction(HomeAction.GroundMeClicked)
        viewModel.onAction(HomeAction.SilentGroundingClicked)
        viewModel.onAction(HomeAction.DismissNoticeClicked)

        assertEquals(
            listOf(
                InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP),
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
