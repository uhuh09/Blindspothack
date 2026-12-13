package com.example.grounding.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.grounding.core.model.Anchor
import com.example.grounding.core.model.SoundMode
import com.example.grounding.feature.support.SupportRoute

internal val ink = Color(0xff112443)
internal val cream = Color(0xfffff8ea)
internal val peach = Color(0xffffd5a3)
internal val mist = Color(0xffccdff8)

internal fun String.titleCase() = lowercase().replaceFirstChar { it.uppercase() }

@Composable
fun HomeRoute(
    modifier: Modifier = Modifier,
    folds: List<Fold> = emptyList(),
    tile: Int = 0,
    consumeTile: (Int) -> Boolean = { false },
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(tile) {
        if (tile > 0 && consumeTile(tile)) viewModel.onAction(HomeAction.Tile)
    }
    HomeScreen(state, viewModel::onAction, modifier, folds)
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    act: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
    folds: List<Fold> = emptyList(),
) {
    var sheet by remember { mutableStateOf<HomePanel?>(null) }
    val open: (HomePanel) -> Unit = {
        // The menu contains the live text cues. Pause only on entering a separate panel.
        if (it != HomePanel.MENU && state.active?.paused == false) act(HomeAction.Pause)
        sheet = it
    }
    val back: () -> Unit = { sheet = if (sheet == HomePanel.MENU) null else HomePanel.MENU }
    BackHandler(sheet != null || state.active != null) {
        if (sheet != null) back() else act(HomeAction.End)
    }
    // A return to Cove or a widget start should never reopen setup over the primary action.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        if (sheet == HomePanel.CHECK_IN) sheet = null
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { sheet = null }
    LaunchedEffect(state.active?.paused) {
        if (state.active?.paused == false && sheet != HomePanel.MENU) sheet = null
    }
    CompositionLocalProvider(LocalContentColor provides cream) {
        BoxWithConstraints(modifier.fillMaxSize().background(ink)) {
            val density = LocalDensity.current
            val pane = CoveLayout.landingPane(constraints.maxWidth, constraints.maxHeight, density.density, folds)
            val paneWidth = with(density) { pane.width.toDp() }
            val panel = sheet
            if (panel == null) Lake()
            Box(
                Modifier
                    // WindowManager reports physical coordinates, including in right-to-left layouts.
                    .align(AbsoluteAlignment.TopLeft)
                    .absoluteOffset { IntOffset(pane.x, pane.y) }
                    .requiredSize(paneWidth, with(density) { pane.height.toDp() })
                    .clipToBounds(),
            ) {
                when (panel) {
                    null -> CoveLanding(state, act) { open(HomePanel.MENU) }
                    HomePanel.SUPPORT ->
                        MaterialTheme(
                            colorScheme =
                                darkColorScheme(
                                    background = ink,
                                    surface = Color(0xff1a3255),
                                    primary = peach,
                                    onPrimary = ink,
                                    onBackground = cream,
                                    onSurface = cream,
                                ),
                        ) { SupportRoute(onBack = back) }
                    else -> key(panel) { CoveSettings(panel, paneWidth, state, act, open, back) { sheet = null } }
                }
            }
        }
    }
}

@Composable
private fun Lake() {
    Image(painterResource(R.drawable.cove_lake), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                0f to ink.copy(.25f),
                0.5f to Color.Transparent,
                0.83f to ink.copy(.42f),
                1f to ink.copy(0.12f),
            ),
        ),
    )
}

@Composable
internal fun Prompt(s: HomeUiState) {
    val active = s.active
    val plan = s.plan
    val (heading, detail) =
        when {
            s.done ->
                when (s.feedback) {
                    "Helpful" -> "Take your time." to "You can come back to these cues whenever you like."
                    "No change" -> "That’s okay." to "There’s no result you need to reach."
                    "Uncomfortable" -> "We’ll stop here." to "Sound is off. Consider reaching out to someone you trust."
                    else -> "Session complete." to "How did this exercise feel for you?"
                }
            active == null -> return
            active.paused -> "Paused." to (active.message ?: "Continue when you want, or end the session here.")
            active.step == 0 ->
                when (plan.mode) {
                    SoundMode.TAPS -> "Notice each tap." to "Feel the rhythm in your hand. There’s nothing to match."
                    SoundMode.SILENT -> "Look around." to "Find an object nearby. Trace its outline with your eyes."
                    SoundMode.SPATIAL, SoundMode.CENTERED -> "Follow the chime." to stringResource(R.string.cue_chime)
                }
            active.step == 1 ->
                when (plan.anchor) {
                    Anchor.HANDS -> "Notice your hands." to stringResource(R.string.cue_hands)
                    Anchor.FEET -> "Notice your feet." to stringResource(R.string.cue_feet)
                    Anchor.COLOR -> "Find a color." to stringResource(R.string.cue_color)
                }
            else -> "Listen to the room." to stringResource(R.string.cue_room)
        }
    Text(heading, fontSize = 22.sp, lineHeight = 28.sp, fontFamily = FontFamily.Serif)
    Text(detail, fontSize = 17.sp, lineHeight = 24.sp, color = mist)
}

@Composable
internal fun Status(s: HomeUiState) {
    val a = s.active
    if (a != null) {
        val seconds = (a.plan.length - a.positionMs + 999) / 1000
        Text(
            stringResource(R.string.home_status, a.step + 1, seconds / 60, seconds % 60),
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
internal fun Link(
    text: String,
    horizontalPadding: Dp,
    click: () -> Unit,
) {
    Box(
        Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = click)
            .padding(horizontal = horizontalPadding, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}
