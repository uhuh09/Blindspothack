package com.example.grounding.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.grounding.core.designsystem.theme.GroundingTheme

/** Stateful entry point: wires the ViewModel. Keep logic out of here. */
@Composable
fun HomeRoute(
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(uiState = uiState, onAction = viewModel::onAction, modifier = modifier)
}

/** Stateless and previewable. Takes state in, sends actions out. */
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (uiState.sessionActive) {
            Text(stringResource(R.string.feature_home_session_active))
        } else {
            Button(
                onClick = { onAction(HomeAction.GroundMeClicked) },
                // Large touch target (architecture spec §13).
                modifier = Modifier.heightIn(min = 72.dp),
            ) {
                Text(stringResource(R.string.feature_home_ground_me))
            }
        }
    }
}

@Preview
@Composable
private fun HomeScreenPreview() {
    GroundingTheme { HomeScreen(uiState = HomeUiState(), onAction = {}) }
}
