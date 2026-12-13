package com.example.grounding.feature.support

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportViewModelTest {
    @Test
    fun `exposes offline US 988 and Crisis Text Line resources by default`() {
        val viewModel = SupportViewModel()
        val resources = viewModel.uiState.value.resources

        assertEquals(3, resources.size)
        val canadian = resources.single { it.id == SupportUiState.CANADIAN_TEXT_LINE_ID }
        assertEquals("686868", canadian.phoneNumber)
        assertTrue(canadian.supportsText)
        val lifeline = resources.first { it.id == SupportUiState.LIFELINE_988_ID }
        assertEquals("988", lifeline.phoneNumber)
        assertTrue(lifeline.supportsCall)
        assertTrue(lifeline.supportsText)

        val crisisText = resources.first { it.id == SupportUiState.CRISIS_TEXT_LINE_ID }
        assertEquals("741741", crisisText.phoneNumber)
        assertTrue(crisisText.supportsText)
    }
}
