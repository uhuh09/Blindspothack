package com.example.grounding.app.replay

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.grounding.app.R
import com.example.grounding.engine.calibration.ReplayFilter.Decision

private val ink = Color(0xff112443)
private val cream = Color(0xfffff8ea)
private val mist = Color(0xffccdff8)
private val peach = Color(0xffffd5a3)

@Composable
internal fun ReplayScreen(
    frame: Frame?,
    choose: (Example) -> Unit,
    clear: () -> Unit,
    start: () -> Unit,
    close: () -> Unit,
) {
    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(ink, Color(0xff1e395e), ink)))
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 22.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.replay_tag), Modifier.weight(1f), color = peach, fontSize = 16.sp)
                TextButton(onClick = close, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.replay_close), color = cream, fontSize = 16.sp)
                }
            }
            key(frame?.example) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 18.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        stringResource(frame?.example?.title ?: R.string.replay_title),
                        Modifier.semantics { heading() },
                        color = cream,
                        fontFamily = FontFamily.Serif,
                        fontSize = 32.sp,
                        lineHeight = 38.sp,
                    )
                    if (frame == null) {
                        Detail(R.string.replay_intro)
                        Example.entries.forEach {
                            Action(it.title, primary = it == Example.CHANGE) { choose(it) }
                        }
                    } else {
                        Readings(frame)
                        Outcome(frame, clear, start)
                    }
                }
            }
        }
    }
}

@Composable
private fun Readings(frame: Frame) {
    val sample = frame.sample
    val time =
        when (frame.step) {
            -1 -> stringResource(R.string.replay_learning)
            0 -> stringResource(R.string.replay_context)
            else -> stringResource(R.string.replay_time, frame.elapsed, frame.total)
        }
    Text(time, color = mist, fontSize = 16.sp, lineHeight = 22.sp)
    Column(
        Modifier.fillMaxWidth().background(ink, RoundedCornerShape(20.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Reading(R.string.replay_motion, R.string.replay_motion_value, sample.motionRms)
        Reading(R.string.replay_use, R.string.replay_use_value, sample.screenActiveSeconds)
        Reading(R.string.replay_pulse, R.string.replay_pulse_value, sample.wearableBpm)
    }
}

@Composable
private fun Reading(
    label: Int,
    format: Int,
    value: Double?,
) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(label), Modifier.weight(1f), color = mist)
        val reading = if (value == null) stringResource(R.string.replay_unavailable) else stringResource(format, value)
        Text(reading, Modifier.weight(1f), color = cream, textAlign = TextAlign.End)
    }
}

@Composable
private fun Outcome(
    frame: Frame,
    clear: () -> Unit,
    start: () -> Unit,
) {
    if (frame.result == null) {
        Detail(R.string.replay_monitor)
        Action(R.string.replay_cancel, click = clear)
        return
    }
    val offer = frame.result == Decision.CANDIDATE
    val explanation =
        when (frame.result) {
            Decision.CANDIDATE -> if (frame.example == Example.MATCH) R.string.replay_false else R.string.replay_found
            Decision.WITHHELD -> R.string.replay_withheld
            Decision.OBSERVING -> R.string.replay_no_change
            else -> R.string.replay_skipped
        }
    Column(
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Detail(explanation)
        Text(
            stringResource(if (offer) R.string.replay_headline else R.string.replay_none),
            color = cream,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Medium,
        )
        if (offer) Detail(R.string.replay_consent)
    }
    if (offer) Action(R.string.replay_start, primary = true, click = start)
    Action(if (offer) R.string.replay_dismiss else R.string.replay_select, click = clear)
}

@Composable
private fun Detail(label: Int) {
    Text(stringResource(label), color = mist, fontSize = 16.sp, lineHeight = 23.sp)
}

@Composable
private fun Action(
    label: Int,
    primary: Boolean = false,
    click: () -> Unit,
) {
    Button(
        onClick = click,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = if (primary) peach else Color(0xff2b4a70),
                contentColor = if (primary) ink else cream,
            ),
        shape = RoundedCornerShape(18.dp),
    ) {
        Text(stringResource(label), fontSize = 17.sp, lineHeight = 23.sp, textAlign = TextAlign.Center)
    }
}
