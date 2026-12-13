package com.example.grounding.feature.support

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/** Provides offline crisis support resources. Never auto-dials or auto-messages anyone. */
@HiltViewModel
class SupportViewModel
    @Inject
    constructor() : ViewModel() {
        private val _uiState = MutableStateFlow(SupportUiState())
        val uiState: StateFlow<SupportUiState> = _uiState.asStateFlow()

        fun onAction(action: SupportAction) {
            // Navigation and user-initiated dial/SMS intents are handled in SupportRoute.
            when (action) {
                SupportAction.BackClicked,
                is SupportAction.DialNumberClicked,
                is SupportAction.TextNumberClicked,
                -> Unit
            }
        }
    }
