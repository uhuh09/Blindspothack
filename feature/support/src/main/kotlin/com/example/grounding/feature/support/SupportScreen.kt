package com.example.grounding.feature.support

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.grounding.core.designsystem.theme.GroundingTheme

/** Stateful entry point: wires [SupportViewModel] and user-initiated dial/SMS intents. */
@Composable
fun SupportRoute(
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    viewModel: SupportViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    SupportScreen(
        uiState = uiState,
        onAction = { action ->
            when (action) {
                SupportAction.BackClicked -> onBack()
                is SupportAction.DialNumberClicked -> openDialer(context, action.phoneNumber)
                is SupportAction.TextNumberClicked -> openMessaging(context, action.phoneNumber)
            }
            viewModel.onAction(action)
        },
        modifier = modifier,
    )
}

/**
 * Offline-accessible crisis information (e.g. US 988) and trusted contacts guidance
 * (architecture spec §11, docs/safety-and-privacy.md #12).
 */
@Composable
fun SupportScreen(
    uiState: SupportUiState,
    onAction: (SupportAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TextButton(
                onClick = { onAction(SupportAction.BackClicked) },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.feature_support_back))
            }

            Text(
                text = stringResource(R.string.feature_support_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )

            Text(
                text = stringResource(R.string.feature_support_disclaimer),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
            )

            uiState.resources.forEach { resource ->
                CrisisResourceCard(resource = resource, onAction = onAction)
            }

            InfoCard(
                title = stringResource(R.string.feature_support_emergency_title),
                description = stringResource(R.string.feature_support_emergency_description),
            )

            InfoCard(
                title = stringResource(R.string.feature_support_trusted_title),
                description = stringResource(R.string.feature_support_trusted_description),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CrisisResourceCard(
    resource: CrisisResource,
    onAction: (SupportAction) -> Unit,
) {
    val (titleRes, descriptionRes, callRes, textRes) =
        when (resource.id) {
            SupportUiState.LIFELINE_988_ID ->
                ResourceStrings(
                    title = R.string.feature_support_988_title,
                    description = R.string.feature_support_988_description,
                    callLabel = R.string.feature_support_call_988,
                    textLabel = R.string.feature_support_text_988,
                )

            SupportUiState.CANADIAN_TEXT_LINE_ID ->
                ResourceStrings(
                    title = R.string.feature_support_canadian_text_title,
                    description = R.string.feature_support_canadian_text_description,
                    callLabel = R.string.feature_support_call_988,
                    textLabel = R.string.feature_support_canadian_text_button,
                )

            else ->
                ResourceStrings(
                    title = R.string.feature_support_crisis_text_title,
                    description = R.string.feature_support_crisis_text_description,
                    callLabel = R.string.feature_support_call_988,
                    textLabel = R.string.feature_support_text_741741,
                )
        }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(descriptionRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            )
            // Wrap the actions before a narrow column breaks a phone number across lines.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val action = Modifier.weight(1f).heightIn(min = 52.dp)
                val padding = PaddingValues(8.dp)
                if (resource.supportsCall) {
                    Button(
                        onClick = { onAction(SupportAction.DialNumberClicked(resource.phoneNumber)) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = action,
                        contentPadding = padding,
                    ) {
                        Text(stringResource(callRes))
                    }
                }
                if (resource.supportsText) {
                    OutlinedButton(
                        onClick = { onAction(SupportAction.TextNumberClicked(resource.phoneNumber)) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = action,
                        contentPadding = padding,
                    ) {
                        Text(stringResource(textRes))
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoCard(
    title: String,
    description: String,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            )
        }
    }
}

private data class ResourceStrings(
    val title: Int,
    val description: Int,
    val callLabel: Int,
    val textLabel: Int,
)

private fun openDialer(
    context: Context,
    phoneNumber: String,
) {
    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneNumber"))
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Safe no-op on devices without a dialer (e.g. Wi-Fi tablets); number remains visible on screen.
    }
}

private fun openMessaging(
    context: Context,
    phoneNumber: String,
) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phoneNumber"))
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Safe no-op on devices without an SMS app; number remains visible on screen.
    }
}

@Preview
@Composable
private fun SupportScreenPreview() {
    GroundingTheme {
        SupportScreen(
            uiState = SupportUiState(),
            onAction = {},
        )
    }
}
