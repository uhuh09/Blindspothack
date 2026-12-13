package com.example.grounding.feature.home

import android.Manifest
import android.app.NotificationManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.grounding.core.model.Anchor
import com.example.grounding.core.model.CovePlan
import com.example.grounding.core.model.SoundMode
import kotlinx.coroutines.delay

internal enum class HomePanel(val title: Int) {
    MENU(R.string.home_menu),
    SUPPORT(R.string.home_support),
    CHECK_IN(R.string.home_check_in),
    DURATION(R.string.home_duration),
    MODE(R.string.home_mode),
    VOICE(R.string.home_voice),
    SETTINGS(R.string.home_settings),
    QUICK(R.string.home_quick),
    ABOUT(R.string.home_about),
}

@Composable
private fun MenuRow(
    panel: HomePanel,
    detail: String? = null,
    open: (HomePanel) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(17.dp))
            .background(cream.copy(alpha = .06f))
            .clickable(role = Role.Button) { open(panel) }
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(panel.title), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            if (detail != null) Text(detail, color = mist, fontSize = 15.sp)
        }
        Canvas(Modifier.size(7.dp, 13.dp)) {
            val right = layoutDirection == LayoutDirection.Ltr
            val x = if (right) 0f else size.width
            val tip = Offset(size.width - x, size.height / 2)
            drawLine(mist, Offset(x, 0f), tip, 1.7.dp.toPx(), StrokeCap.Round)
            drawLine(mist, tip, Offset(x, size.height), 1.7.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
internal fun sessionLengthLabel(seconds: Int): String =
    if (seconds == 180) {
        stringResource(R.string.home_minutes)
    } else {
        pluralStringResource(R.plurals.home_seconds, seconds, seconds)
    }

@Composable
private fun HomeMenu(
    state: HomeUiState,
    act: (HomeAction) -> Unit,
    open: (HomePanel) -> Unit,
) {
    val plan = state.plan
    val active = state.active
    MenuRow(HomePanel.SUPPORT, stringResource(R.string.home_support_detail), open)
    if (active == null) {
        MenuRow(HomePanel.CHECK_IN, stringResource(R.string.home_check_private), open)
        MenuRow(HomePanel.DURATION, sessionLengthLabel(plan.duration), open)
        MenuRow(HomePanel.MODE, plan.mode.name.titleCase(), open)
        val voice = if (plan.voice) R.string.home_voice_on else R.string.home_voice_off
        MenuRow(HomePanel.VOICE, stringResource(voice), open)
        MenuRow(HomePanel.SETTINGS, open = open)
        MenuRow(HomePanel.QUICK, open = open)
    } else {
        Prompt(state)
        Status(state)
        Option(stringResource(if (active.paused) R.string.home_resume else R.string.home_pause), playback = true) {
            act(if (active.paused) state.playAction() else HomeAction.Pause)
        }
        Option(stringResource(R.string.home_repeat)) { act(HomeAction.Repeat) }
        Option(stringResource(if (active.step == 2) R.string.home_finish else R.string.home_next)) {
            act(HomeAction.Next)
        }
        if (plan.audible) Option(stringResource(R.string.home_quiet)) { act(HomeAction.Quiet) }
    }
    MenuRow(HomePanel.ABOUT, open = open)
    if (active == null) {
        Text(stringResource(R.string.home_saved), color = mist, fontSize = 14.sp, lineHeight = 21.sp)
    }
    if (state.done) {
        Prompt(state)
        val revision = state.outcomeRevision
        if (state.feedback == null && revision != null) {
            for (choice in listOf("Helpful", "No change", "Uncomfortable")) {
                Option(choice) { act(HomeAction.Reflect(choice, revision)) }
            }
        }
    }
}

private const val SCREEN_TIMEOUT_MS = 60_000L
private const val SECOND_TAP_GUARD_MS = 400L

@Composable
private fun PrivateCheckIn(
    state: HomeUiState,
    act: (HomeAction) -> Unit,
    close: () -> Unit,
) {
    val revision = remember { state.playbackRevision }
    // Only the current step exists, without an answer value or saved state.
    var offer by remember { mutableStateOf(false) }
    val opened = remember(offer) { SystemClock.elapsedRealtime() }
    val current = state.active == null && state.playbackRevision == revision
    LaunchedEffect(offer, current) {
        if (current) delay(SCREEN_TIMEOUT_MS)
        close()
    }
    if (!current) return
    if (offer) {
        Text(stringResource(R.string.home_check_offer), fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.home_check_detail), color = mist)
        Option(stringResource(R.string.home_check_start)) {
            val age = SystemClock.elapsedRealtime() - opened
            if (age in SECOND_TAP_GUARD_MS until SCREEN_TIMEOUT_MS) {
                act(HomeAction.CheckInTaps(revision))
                close()
            }
        }
        Option(stringResource(R.string.home_check_later), click = close)
    } else {
        Text(stringResource(R.string.home_check_question), fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.home_check_info), color = mist)
        for (label in listOf(R.string.home_check_yes, R.string.home_check_unsure)) {
            Option(stringResource(label)) {
                if (SystemClock.elapsedRealtime() - opened < SCREEN_TIMEOUT_MS) offer = true else close()
            }
        }
        Option(stringResource(R.string.home_check_skip), click = close)
    }
}

@Composable
private fun Option(
    title: String,
    detail: String? = null,
    chosen: Boolean = false,
    playback: Boolean = false,
    click: () -> Unit,
) {
    val shape = RoundedCornerShape(17.dp)
    val button = if (playback) Modifier.sessionClick(click) else Modifier.clickable(role = Role.Button, onClick = click)
    Column(
        Modifier
            .fillMaxWidth()
            .background(cream.copy(if (chosen) .12f else .04f), shape)
            .border(1.dp, if (chosen) peach else mist.copy(.23f), shape)
            .semantics { selected = chosen }
            .then(button)
            .padding(16.dp),
    ) {
        Text(if (chosen) "✓  $title" else title, fontWeight = FontWeight.SemiBold)
        if (detail != null) Text(detail, color = mist, fontSize = 15.sp)
    }
}

@Composable
internal fun CoveSettings(
    panel: HomePanel,
    paneWidth: Dp,
    state: HomeUiState,
    act: (HomeAction) -> Unit,
    open: (HomePanel) -> Unit,
    back: () -> Unit,
    close: () -> Unit,
) {
    val plan = state.plan
    val nested = panel != HomePanel.MENU
    // On a short, narrow fold a wrapped title can leave no space to scroll to Pause.
    // Keep Stop and Done pinned. Let the heading scroll if it cannot fit beside them.
    val stop = state.stopClick(act, close)
    val showStop = stop != null && !nested
    val compact = !headerFits(paneWidth, nested, showStop)
    val scrollTitle = nested || compact
    val linkPadding = if (nested && compact) 4.dp else 10.dp

    fun save(update: (CovePlan) -> CovePlan) = act(HomeAction.Change(update))
    Column(
        Modifier.fillMaxSize().background(ink).padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Scrolling rows must not reduce the fixed buttons' bounds in the Android accessibility tree.
        Column(Modifier.zIndex(1f).widthIn(max = 520.dp).fillMaxWidth().padding(vertical = 8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (nested) {
                    Link(stringResource(R.string.home_menu), linkPadding, back)
                } else if (scrollTitle) {
                    Spacer(Modifier.weight(1f))
                } else {
                    PanelTitle(panel, Modifier.weight(1f))
                }
                if (stop != null && !nested) {
                    val stopLabel = stringResource(R.string.home_stop_session)
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(cream)
                            .sessionClick(stop)
                            .semantics { contentDescription = stopLabel },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(16.dp).background(ink, RoundedCornerShape(3.dp)))
                    }
                }
                Link(stringResource(R.string.home_done), linkPadding, close)
            }
        }
        Column(
            Modifier
                .widthIn(
                    max = 520.dp,
                ).fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (panel == HomePanel.MENU) 9.dp else 15.dp),
        ) {
            if (scrollTitle) PanelTitle(panel)
            when (panel) {
                HomePanel.MENU -> HomeMenu(state, act, open)
                HomePanel.CHECK_IN -> PrivateCheckIn(state, act, close)
                HomePanel.SUPPORT -> Unit // Hosted by SupportRoute in HomeScreen.
                HomePanel.DURATION -> {
                    Text("Each session has three equal steps. Repeat or skip any of them.")
                    CovePlan.supportedDurations.forEach { time ->
                        Option(
                            sessionLengthLabel(time),
                            "${time / 3} seconds per step",
                            plan.duration == time,
                        ) {
                            save { it.copy(duration = time) }
                            back()
                        }
                    }
                }
                HomePanel.MODE ->
                    SoundMode.entries.forEach { mode ->
                        val detail =
                            when (mode) {
                                SoundMode.SPATIAL -> "Chimes come from the left, right and center."
                                SoundMode.CENTERED -> "Each chime stays in front of you."
                                SoundMode.TAPS -> stringResource(R.string.home_taps_detail)
                                SoundMode.SILENT -> stringResource(R.string.home_silent_detail)
                            }
                        Option(mode.name.titleCase(), detail, mode == plan.mode) {
                            save { it.copy(mode = mode) }
                            back()
                        }
                    }
                HomePanel.SETTINGS ->
                    if (stop != null) {
                        Text(stringResource(R.string.home_while_paused))
                        Option(stringResource(R.string.home_stop_session), playback = true, click = stop)
                    } else {
                        Text("Sound level    ${(plan.gain * 100).toInt()}%", fontWeight = FontWeight.SemiBold)
                        val level = stringResource(R.string.home_sound_level)
                        Slider(
                            modifier = Modifier.semantics { contentDescription = level },
                            value = plan.gain,
                            onValueChange = { gain -> save { it.copy(gain = gain) } },
                            valueRange = CovePlan.gainRange,
                            colors = SliderDefaults.colors(thumbColor = peach, activeTrackColor = peach),
                        )
                        Text("Your second cue", fontWeight = FontWeight.SemiBold)
                        Anchor.entries.forEach { anchor ->
                            val detail =
                                when (anchor) {
                                    Anchor.HANDS -> "Notice the texture under your hands."
                                    Anchor.FEET -> "Notice the surface supporting your feet."
                                    Anchor.COLOR -> "Find a color nearby."
                                }
                            Option(anchor.name.titleCase(), detail, anchor == plan.anchor) {
                                save { it.copy(anchor = anchor) }
                            }
                        }
                        Row(
                            Modifier.heightIn(min = 48.dp).toggleable(plan.taps, role = Role.Switch) { taps ->
                                save { it.copy(taps = taps) }
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.home_taps), Modifier.weight(1f))
                            Switch(plan.taps, onCheckedChange = null)
                        }
                        Text(
                            "Requires vibration support. Only your preferences are saved on this device.",
                            color = mist,
                        )
                    }
                HomePanel.VOICE -> {
                    Text("A recorded guide speaks at each step. Start at low volume.")
                    val connection = state.privateConnection
                    if (plan.voice) {
                        Option(
                            stringResource(R.string.home_voice_disable),
                            stringResource(R.string.home_voice_disable_detail),
                        ) {
                            save { it.copy(voiceConnection = null) }
                            back()
                        }
                    } else if (connection != null && plan.audible) {
                        Option("These are my headphones", "Turn on voice for this private connection.") {
                            act(HomeAction.ConfirmVoice(connection, state.voiceRevision))
                            back()
                        }
                    } else {
                        Text(
                            "Select Spatial or Centered and connect headphones. Voice stays off " +
                                "through speakers and unverified Bluetooth outputs.",
                            color = mist,
                        )
                    }
                }
                HomePanel.QUICK -> {
                    Text("Start from Quick Settings", fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.quick_start_instructions))
                    Text(
                        "Chimes may play through speakers. For silent prompts, choose Taps or Silent before starting.",
                        color = mist,
                    )
                    NotificationOptions()
                }
                HomePanel.ABOUT -> {
                    Text(stringResource(R.string.home_how))
                    Text(
                        "Stay somewhere you can pause safely. Never use Cove while driving. Stop if you " +
                            "feel uncomfortable.",
                    )
                    Text(
                        "Cove works offline. It doesn’t detect episodes, diagnose or treat " +
                            "dissociation. Your responses aren’t saved.",
                        color = mist,
                    )
                    Text(
                        "If symptoms keep coming back or cause distress, consider talking with a " +
                            "healthcare professional. If you’re in immediate danger, contact local emergency services.",
                        color = mist,
                    )
                }
            }
        }
    }
}

@Composable
private fun headerFits(
    paneWidth: Dp,
    nested: Boolean,
    showStop: Boolean,
): Boolean {
    val measure = rememberTextMeasurer()
    val style = LocalTextStyle.current
    val link = style.copy(fontWeight = FontWeight.Medium, fontSize = 16.sp)
    val title = if (nested) link else style.copy(fontFamily = FontFamily.Serif, fontSize = 26.sp)
    val menu = measure.measure(stringResource(R.string.home_menu), title)
    val done = measure.measure(stringResource(R.string.home_done), link)
    val available = minOf(520.dp, paneWidth - 32.dp) - if (showStop) 48.dp else 0.dp
    val padding = if (nested) 40.dp else 20.dp
    return with(LocalDensity.current) { (menu.size.width + done.size.width).toDp() + padding <= available }
}

@Composable
private fun PanelTitle(
    panel: HomePanel,
    modifier: Modifier = Modifier,
) {
    Text(
        stringResource(panel.title),
        modifier.semantics { heading() },
        fontFamily = FontFamily.Serif,
        fontSize = 26.sp,
        lineHeight = 31.sp,
    )
}

@Composable
private fun NotificationOptions() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val manager = context.getSystemService(NotificationManager::class.java)
    var enabled by remember { mutableStateOf(manager.areNotificationsEnabled()) }
    var denied by remember { mutableStateOf(false) }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            enabled = it
            denied = !it
        }
    when {
        enabled -> Text(stringResource(R.string.quick_media_controls), color = mist)
        denied -> Text("You can enable playback controls in Android’s notification settings for Cove.", color = mist)
        else ->
            Option(
                "Show playback controls",
                "Allow notifications to pause or end audio while Cove is in the background.",
            ) {
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
    }
}
