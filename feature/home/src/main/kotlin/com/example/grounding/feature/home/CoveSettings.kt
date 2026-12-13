package com.example.grounding.feature.home

import android.Manifest
import android.app.NotificationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.grounding.core.model.Anchor
import com.example.grounding.core.model.CovePlan
import com.example.grounding.core.model.SoundMode

@Composable
private fun Option(
    title: String,
    detail: String,
    chosen: Boolean = false,
    click: () -> Unit,
) {
    val shape = RoundedCornerShape(17.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .background(cream.copy(if (chosen) .12f else .04f), shape)
            .border(1.dp, if (chosen) peach else mist.copy(.23f), shape)
            .semantics { selected = chosen }
            .clickable(role = Role.Button, onClick = click)
            .padding(16.dp),
    ) {
        Text(if (chosen) "✓  $title" else title, fontWeight = FontWeight.SemiBold)
        Text(detail, color = mist, fontSize = 15.sp)
    }
}

@Composable
internal fun CoveSettings(
    panel: String,
    state: HomeUiState,
    act: (HomeAction) -> Unit,
    close: () -> Unit,
) {
    val plan = state.plan
    val save: (CovePlan) -> Unit = { act(HomeAction.Change(it)) }
    Column(
        Modifier.fillMaxSize().background(ink).padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(panel, Modifier.weight(1f), fontFamily = FontFamily.Serif, fontSize = 26.sp, lineHeight = 29.sp)
            Link("Done", 16, close)
        }
        Column(
            Modifier
                .widthIn(
                    max = 520.dp,
                ).fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(15.dp),
        ) {
            when (panel) {
                "Session length" -> {
                    Text("Each session has three equal steps. Repeat or skip any of them.")
                    listOf(30, 90, 180).forEach { time ->
                        Option(
                            if (time ==
                                180
                            ) {
                                "3 minutes"
                            } else {
                                "$time seconds"
                            },
                            "${time / 3} seconds per step",
                            plan.duration == time,
                        ) {
                            save(plan.copy(duration = time))
                            close()
                        }
                    }
                }
                "Sound mode" ->
                    SoundMode.entries.forEach { mode ->
                        val detail =
                            when (mode) {
                                SoundMode.SPATIAL -> "Chimes come from the left, right and center."
                                SoundMode.CENTERED -> "Each chime stays in front of you."
                                SoundMode.TAPS -> "Soft taps and text. Keep Cove open."
                                SoundMode.SILENT -> "Read one prompt at a time without sound."
                            }
                        Option(mode.name.titleCase(), detail, mode == plan.mode) {
                            save(plan.copy(mode = mode))
                            close()
                        }
                    }
                "Settings" ->
                    if (state.active != null) {
                        Text("Your session is paused. End it to change your preferences.")
                        Option("End session", "Return to the start") {
                            act(HomeAction.End)
                            close()
                        }
                    } else {
                        Text("Sound level    ${(plan.gain * 100).toInt()}%", fontWeight = FontWeight.SemiBold)
                        Slider(
                            value = plan.gain,
                            onValueChange = { save(plan.copy(gain = it)) },
                            valueRange = .01f..1f,
                            colors = SliderDefaults.colors(thumbColor = peach, activeTrackColor = peach),
                        )
                        Text("Your second cue", fontWeight = FontWeight.SemiBold)
                        Anchor.entries.forEach {
                            val detail =
                                when (it) {
                                    Anchor.HANDS -> "Notice the texture under your hands."
                                    Anchor.FEET -> "Notice the surface supporting your feet."
                                    Anchor.COLOR -> "Find a color nearby."
                                }
                            Option(it.name.titleCase(), detail, it == plan.anchor) { save(plan.copy(anchor = it)) }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Tap along with chimes", Modifier.weight(1f))
                            Switch(plan.taps, { save(plan.copy(taps = it)) })
                        }
                        Text(
                            "Requires vibration support. Only your preferences are saved on this device.",
                            color = mist,
                        )
                    }
                "Voice guide" -> {
                    Text("A recorded guide speaks at each step. Start at low volume.")
                    if (state.wired && plan.audible) {
                        Option("These are my headphones", "Turn on voice for this private wired connection.") {
                            save(plan.copy(voice = true))
                            close()
                        }
                    } else {
                        Text(
                            "Select Spatial or Centered and connect wired headphones. Voice stays off " +
                                "through speakers and unverified Bluetooth outputs.",
                            color = mist,
                        )
                    }
                }
                "Quick start" -> {
                    Text("Start from Quick Settings", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Open your phone’s Quick Settings, edit the tiles and add Start Cove. Tap it to " +
                            "start your last setup. If a session is playing, it opens that session.",
                    )
                    Text(
                        "Chimes may play through speakers. For silent prompts, choose Taps or Silent before starting.",
                        color = mist,
                    )
                    NotificationOptions()
                }
                else -> {
                    Text(
                        "Tap the sun. Follow the chimes, notice a texture or color, then listen for a " +
                            "sound around you.",
                    )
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
        enabled -> Text("You can pause or end audio from your playback notification.", color = mist)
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
