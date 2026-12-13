package com.example.grounding.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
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
    consumeTile: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(tile) {
        if (tile > 0) {
            viewModel.onAction(HomeAction.Tile)
            consumeTile()
        }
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
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    val open: (String) -> Unit = {
        if (state.active?.paused == false) act(HomeAction.Pause)
        sheet = it
    }
    BackHandler(sheet != null || state.active != null || state.done) {
        if (sheet != null) sheet = null else act(HomeAction.End)
    }
    LaunchedEffect(state.active?.paused) { if (state.active?.paused == false) sheet = null }
    CompositionLocalProvider(LocalContentColor provides cream) {
        Box(Modifier.fillMaxSize().background(ink)) {
            BoxWithConstraints(modifier) {
                val density = LocalDensity.current
                val panes = CoveLayout.panes(constraints.maxWidth, constraints.maxHeight, density.density, folds)
                val single = panes.size == 1
                val triple = panes.size == 3
                panes.forEachIndexed { i, pane ->
                    val art = i == if (triple) 1 else 0
                    val info = i == if (triple) 0 else panes.lastIndex
                    val dock = i == panes.lastIndex
                    val width = with(density) { pane.width.toDp() }
                    val height = with(density) { pane.height.toDp() }
                    Box(
                        Modifier
                            .absoluteOffset {
                                IntOffset(
                                    pane.x,
                                    pane.y,
                                )
                            }.requiredSize(width, height)
                            .clipToBounds(),
                    ) {
                        val panel = sheet
                        if (dock && panel == "Support") {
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
                            ) {
                                SupportRoute(onBack = { sheet = null })
                            }
                        } else if (dock && panel != null) {
                            CoveSettings(panel, state, act) { sheet = null }
                        } else if (single && (width < 340.dp || density.fontScale > 1.05f || height < 655.dp)) {
                            // Intrinsic text height takes precedence over the illustrated horizon.
                            Lake()
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .heightIn(min = height)
                                    .background(ink.copy(.44f))
                                    .padding(vertical = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                Header(open)
                                Prompt(state)
                                Playback(state, act, Modifier.padding(vertical = 32.dp))
                                Status(state, act)
                                if (state.active == null && !state.done) Link("Quick start") { open("Quick start") }
                                Controls(state, act, open)
                            }
                        } else if (single) {
                            val h = height
                            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                                Box(Modifier.fillMaxWidth().height(h)) {
                                    Lake()
                                    Header(
                                        open,
                                        Modifier.align(Alignment.TopCenter).padding(top = minOf(28.dp, h * 0.024f)),
                                    )
                                    Box(
                                        Modifier.fillMaxWidth().height(h * 0.235f).offset(y = h * 0.107f),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Prompt(state)
                                    }
                                    Playback(state, act, Modifier.align(Alignment.Center).offset(y = -h * 0.034f))
                                    Column(
                                        Modifier.align(Alignment.Center).offset(y = h * 0.19f),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Status(state, act)
                                        if (state.active == null &&
                                            !state.done
                                        ) {
                                            Link("Quick start") { open("Quick start") }
                                        }
                                    }
                                    Box(
                                        Modifier
                                            .align(
                                                Alignment.BottomCenter,
                                            ).padding(bottom = minOf(38.dp, h * 0.026f)),
                                    ) {
                                        Controls(state, act, open)
                                    }
                                }
                            }
                        } else if (art) {
                            Lake()
                            if (height < 300.dp || width < 300.dp || density.fontScale > 1.25f) {
                                Column(
                                    Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .heightIn(min = height)
                                        .background(ink.copy(.34f)),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Playback(state, act, Modifier.padding(vertical = 28.dp))
                                    Status(state, act)
                                }
                            } else {
                                Playback(state, act, Modifier.align(Alignment.Center).offset(y = -height * 0.034f))
                                Box(Modifier.align(Alignment.Center).offset(y = height * 0.26f)) { Status(state, act) }
                            }
                        } else {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(
                                        rememberScrollState(),
                                    ).heightIn(min = height)
                                    .padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = if (triple) Arrangement.SpaceEvenly else Arrangement.SpaceBetween,
                            ) {
                                if (info) {
                                    Header(open)
                                    Prompt(state)
                                }
                                if (dock) {
                                    if (triple) Text("Session", fontSize = 26.sp, fontFamily = FontFamily.Serif)
                                    if (state.active == null && !state.done) Link("Quick start") { open("Quick start") }
                                    Controls(state, act, open)
                                }
                            }
                        }
                    }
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
                0.55f to Color.Transparent,
                0.68f to ink.copy(0.56f),
                1f to ink.copy(0.12f),
            ),
        ),
    )
}

@Composable
private fun Header(
    open: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.widthIn(max = 580.dp).fillMaxWidth().padding(horizontal = 14.dp)) {
        val scale = LocalDensity.current.fontScale
        val available = maxWidth
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(28.dp)) {
                drawArc(
                    peach,
                    180f,
                    180f,
                    false,
                    topLeft = Offset(size.width * .23f, size.height * .37f),
                    size = size * .54f,
                    style = Stroke(2.dp.toPx()),
                )
                drawLine(peach, Offset(0f, size.height * .68f), Offset(size.width, size.height * .68f), 2.dp.toPx())
                drawLine(
                    peach,
                    Offset(size.width * .22f, size.height * .82f),
                    Offset(size.width * .78f, size.height * .82f),
                    1.dp.toPx(),
                )
                for (i in -2..2) {
                    val radians = i * 0.67
                    val delta = Offset(kotlin.math.sin(radians).toFloat(), -kotlin.math.cos(radians).toFloat())
                    val center = Offset(size.width * .5f, size.height * .64f)
                    drawLine(
                        peach,
                        center + delta * (size.width * .36f),
                        center + delta * (size.width * .46f),
                        1.5.dp.toPx(),
                    )
                }
            }
            if (available > 264.dp * scale) {
                Text("Cove", Modifier.padding(start = 7.dp), fontFamily = FontFamily.Serif, fontSize = 28.sp)
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (available > 220.dp * scale) {
                    Link(if (available > 360.dp * scale) "How it works" else "Help") { open("How it works") }
                } else {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clickable(role = Role.Button) { open("How it works") }
                            .semantics { contentDescription = "How it works" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("?")
                    }
                }
            }
            Link("Support", 13) { open("Support") }
            Box(
                Modifier
                    .size(
                        46.dp,
                    ).clip(CircleShape)
                    .background(cream.copy(.1f))
                    .border(1.dp, cream.copy(.28f), CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Settings") { open("Settings") }
                    .semantics { contentDescription = "Settings" },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(19.dp)) {
                    for (i in 0..2) {
                        val y = size.height * (.2f + .3f * i)
                        drawLine(cream, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx())
                        drawCircle(cream, 2.3.dp.toPx(), Offset(size.width * (if (i == 1) .7f else .3f), y))
                    }
                }
            }
        }
    }
}

@Composable
private fun Prompt(s: HomeUiState) {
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
            active == null ->
                "Take a moment." to
                    when (plan.mode) {
                        SoundMode.TAPS -> "Follow gentle taps back to your surroundings."
                        SoundMode.SILENT -> "Three quiet prompts to notice the world around you."
                        else -> "Follow gentle sounds back to your surroundings."
                    }
            active.paused -> "Paused." to (active.message ?: "Continue when you want, or end the session here.")
            active.step == 0 ->
                when (plan.mode) {
                    SoundMode.TAPS -> "Notice each tap." to "Feel the rhythm in your hand. There’s nothing to match."
                    SoundMode.SILENT -> "Look around." to "Find an object nearby. Trace its outline with your eyes."
                    SoundMode.SPATIAL -> "Follow the chime." to "Notice where each chime seems to come from."
                    SoundMode.CENTERED -> "Follow the chime." to "Notice the sound as it rises and fades."
                }
            active.step == 1 ->
                when (plan.anchor) {
                    Anchor.HANDS -> "Notice your hands." to "Feel what your hands are touching. Notice the texture."
                    Anchor.FEET -> "Notice your feet." to "Notice the surface supporting your feet."
                    Anchor.COLOR -> "Find a color." to "Find a color nearby. Notice where it gets lighter or darker."
                }
            else -> "Listen to the room." to "Notice one sound around you, or a moment of quiet."
        }
    BoxWithConstraints(Modifier.widthIn(max = 490.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        val line = minOf(if (active == null && !s.done) 48f else 41f, maxWidth.value / (heading.length * 0.51f))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                heading,
                fontFamily = FontFamily.Serif,
                fontSize = line.sp,
                lineHeight = (line * 1.15f).sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                detail,
                fontSize = 17.sp,
                lineHeight = 23.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 370.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Playback(
    s: HomeUiState,
    act: (HomeAction) -> Unit,
    modifier: Modifier,
) {
    val a = s.active
    val pause = a != null && !a.paused
    val label =
        if (pause) {
            "Pause session"
        } else if (a == null) {
            "Start session"
        } else {
            "Resume session"
        }
    BoxWithConstraints(modifier.widthIn(max = 620.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
        val d = minOf(maxWidth * .31f, maxHeight * .164f, 160.dp).coerceAtLeast(56.dp)
        val stacked = a != null && maxWidth < 275.dp * LocalDensity.current.fontScale
        val nextLabel = if (a?.step == 2) "Finish" else "Next"
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (a != null && !stacked) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Link("Repeat") { act(HomeAction.Repeat) }
                        }
                        Spacer(Modifier.size(d))
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Link(nextLabel) { act(HomeAction.Next) }
                        }
                    }
                }
                Canvas(Modifier.size(d)) {
                    val u = size.width
                    drawCircle(cream.copy(.24f), u * .77f, style = Stroke(1.dp.toPx()))
                    drawCircle(cream.copy(.48f), u * .63f, style = Stroke(1.dp.toPx()))
                    if (a !=
                        null
                    ) {
                        drawArc(
                            cream,
                            -90f,
                            360f * a.positionMs / a.plan.length,
                            false,
                            topLeft = Offset(-u * .05f, -u * .05f),
                            size =
                                size * 1.1f,
                            style = Stroke(3.dp.toPx()),
                        )
                    }
                    drawCircle(Brush.linearGradient(listOf(cream, peach)))
                    val symbol = Color(0xff3c3341)
                    if (pause) {
                        listOf(.405f, .555f).forEach { x ->
                            drawLine(symbol, Offset(u * x, u * .37f), Offset(u * x, u * .63f), u * .085f)
                        }
                    } else if (s.done) {
                        drawLine(symbol, Offset(u * .34f, u * .5f), Offset(u * .45f, u * .61f), u * .05f)
                        drawLine(symbol, Offset(u * .45f, u * .61f), Offset(u * .66f, u * .37f), u * .05f)
                    } else {
                        drawPath(
                            Path().apply {
                                moveTo(u * .43f, u * .36f)
                                lineTo(u * .66f, u * .5f)
                                lineTo(u * .43f, u * .64f)
                                close()
                            },
                            symbol,
                        )
                    }
                }
                if (!s.done) {
                    Box(
                        Modifier
                            .size(d)
                            .clip(CircleShape)
                            .clickable(role = Role.Button) {
                                act(if (pause) HomeAction.Pause else HomeAction.Start)
                            }.semantics { contentDescription = label },
                    )
                }
            }
            if (stacked) {
                FlowRow(
                    Modifier.fillMaxWidth().padding(top = d * .3f),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    Link("Repeat") { act(HomeAction.Repeat) }
                    Link(nextLabel) { act(HomeAction.Next) }
                }
            }
        }
    }
}

@Composable
private fun Status(
    s: HomeUiState,
    act: (HomeAction) -> Unit,
) {
    val a = s.active
    if (a != null) {
        val seconds = (a.plan.length - a.positionMs + 999) / 1000
        Text(
            "Step ${a.step + 1} of 3   ·   ${seconds / 60}:${(seconds % 60).toString().padStart(2,'0')}",
            fontWeight = FontWeight.SemiBold,
        )
    } else if (!s.done) {
        Link("Start session", 19) { act(HomeAction.Start) }
    }
}

@Composable
internal fun Link(
    text: String,
    size: Int = 14,
    click: () -> Unit,
) {
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = click)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = size.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Controls(
    s: HomeUiState,
    act: (HomeAction) -> Unit,
    open: (String) -> Unit,
) {
    val a = s.active
    Column(
        Modifier.widthIn(max = 510.dp).fillMaxWidth().padding(horizontal = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (s.done) {
            if (s.feedback == null) {
                FlowRow(horizontalArrangement = Arrangement.Center) {
                    for (choice in listOf(
                        "Helpful",
                        "No change",
                        "Uncomfortable",
                    )) {
                        Link(choice, 13) { act(HomeAction.Reflect(choice)) }
                    }
                }
            }
            Link("Back to start") { act(HomeAction.End) }
        } else if (a != null) {
            FlowRow(horizontalArrangement = Arrangement.Center) {
                Button(
                    onClick = {
                        act(HomeAction.End)
                    },
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = cream,
                            contentColor = ink,
                        ),
                ) { Text("End session") }
                if (a.plan.audible) Link("Use silence") { act(HomeAction.Quiet) }
            }
            Text(
                if (a.plan.audible &&
                    !a.paused
                ) {
                    "Audio continues with your phone locked."
                } else {
                    "Skip any cue or stop at any time."
                },
                color = mist,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
            )
        } else {
            val plan = s.plan
            FlowRow(
                Modifier
                    .fillMaxWidth()
                    .clip(
                        RoundedCornerShape(28.dp),
                    ).border(1.dp, cream.copy(.35f), RoundedCornerShape(28.dp))
                    .background(ink.copy(.76f))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                Link(if (plan.duration == 180) "3 min ⌄" else "${plan.duration} sec ⌄") { open("Session length") }
                Link(plan.mode.name.titleCase() + " ⌄") { open("Sound mode") }
                Row(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .toggleable(plan.voice, role = Role.Switch) {
                            if (!it) act(HomeAction.Change(plan.copy(voice = false))) else open("Voice guide")
                        }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text("Voice", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Canvas(
                        Modifier.size(32.dp, 19.dp).background(if (plan.voice) peach else mist.copy(.32f), CircleShape),
                    ) {
                        drawCircle(
                            if (plan.voice) ink else cream,
                            7.5.dp.toPx(),
                            Offset(
                                if (plan.voice) {
                                    size.width -
                                        size.height / 2
                                } else {
                                    size.height / 2
                                },
                                size.height / 2,
                            ),
                        )
                    }
                }
            }
            Text(
                when {
                    !plan.audible -> "No audio · Keep Cove open."
                    plan.voice -> "Voice on. Keep your headphones connected."
                    else -> "Try headphones at low volume."
                },
                fontSize = 13.sp,
                color = mist,
                textAlign = TextAlign.Center,
            )
        }
    }
}
