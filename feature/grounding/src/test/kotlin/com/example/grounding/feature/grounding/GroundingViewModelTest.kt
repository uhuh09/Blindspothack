package com.example.grounding.feature.grounding

import app.cash.turbine.test
import com.example.grounding.core.model.GroundingPhase
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.SessionOutcome
import com.example.grounding.core.model.TriggerRelevance
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import com.example.grounding.engine.safety.AllowedOutput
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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GroundingViewModelTest {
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
    fun `maps Active and OutcomeCheck states from coordinator including automatic offer relevance prompt`() =
        runTest(testDispatcher) {
            val coordinator = FakeGroundingCoordinator()
            val viewModel = GroundingViewModel(coordinator)

            viewModel.uiState.test {
                assertEquals(GroundingScreenMode.Inactive, awaitItem().mode)

                coordinator.activeOutput.value = AllowedOutput.AUDIO
                coordinator.state.value =
                    InterventionState.Active("s-1", GroundingProfile.STANDARD, GroundingPhase.ARRIVAL)
                testScheduler.runCurrent()
                assertEquals(
                    GroundingScreenMode.Active(
                        profile = GroundingProfile.STANDARD,
                        phase = GroundingPhase.ARRIVAL,
                        output = AllowedOutput.AUDIO,
                    ),
                    expectMostRecentItem().mode,
                )

                coordinator.activeOutput.value = null
                coordinator.state.value =
                    InterventionState.OutcomeCheck(
                        sessionId = "s-1",
                        profile = GroundingProfile.STANDARD,
                        initiationSource = InitiationSource.AUTOMATIC_OFFER,
                    )
                testScheduler.runCurrent()
                assertEquals(
                    GroundingScreenMode.OutcomeCheck(
                        profile = GroundingProfile.STANDARD,
                        askTriggerRelevance = true,
                        selectedTriggerRelevance = TriggerRelevance.UNKNOWN,
                    ),
                    expectMostRecentItem().mode,
                )
            }
        }

    @Test
    fun `dispatches Stop, OutcomeSubmitted with optional trigger relevance, and OutcomeSkipped`() {
        val coordinator = FakeGroundingCoordinator()
        coordinator.state.value =
            InterventionState.OutcomeCheck(
                sessionId = "s-2",
                profile = GroundingProfile.GENTLE,
                initiationSource = InitiationSource.AUTOMATIC_OFFER,
            )
        val viewModel = GroundingViewModel(coordinator)

        viewModel.onAction(GroundingAction.EndSessionClicked)
        viewModel.onAction(GroundingAction.TriggerRelevanceSelected(TriggerRelevance.NEEDED))
        viewModel.onAction(GroundingAction.OutcomeSelected(SessionOutcome.MORE_CONNECTED))
        viewModel.onAction(GroundingAction.OutcomeSelected(SessionOutcome.SKIPPED))
        viewModel.onAction(GroundingAction.SkipOutcomeClicked)

        assertEquals(
            listOf(
                InterventionEvent.Stop,
                InterventionEvent.OutcomeSubmitted(
                    outcome = SessionOutcome.MORE_CONNECTED,
                    triggerRelevance = TriggerRelevance.NEEDED,
                ),
                InterventionEvent.OutcomeSkipped,
                InterventionEvent.OutcomeSkipped,
            ),
            coordinator.events,
        )
    }
}

private class FakeGroundingCoordinator : InterventionCoordinator {
    override val state = MutableStateFlow<InterventionState>(InterventionState.Idle)
    override val activeOutput = MutableStateFlow<AllowedOutput?>(null)
    override val lastBlockReason = MutableStateFlow<BlockReason?>(null)
    val events = mutableListOf<InterventionEvent>()

    override fun dispatch(event: InterventionEvent) {
        events += event
    }
}
