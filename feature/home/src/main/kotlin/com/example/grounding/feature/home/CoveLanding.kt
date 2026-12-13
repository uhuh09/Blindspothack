package com.example.grounding.feature.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun CoveLanding(
    state: HomeUiState,
    act: (HomeAction) -> Unit,
    menu: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val diameter =
            minOf(maxWidth * .56f, maxHeight * .43f, (maxWidth * .46f).coerceIn(132.dp, 224.dp))
                .coerceAtLeast(48.dp)
        val name = stringResource(R.string.cove_name)
        val showName = maxWidth >= 200.dp
        Row(
            Modifier
                .fillMaxWidth()
                .padding(
                    start = minOf(36.dp, maxWidth * .06f),
                    end = minOf(24.dp, maxWidth * .035f),
                    top = minOf(24.dp, maxHeight * .025f),
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.clearAndSetSemantics { contentDescription = name },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CoveMark()
                if (showName) {
                    Text(
                        name,
                        fontFamily = FontFamily.Serif,
                        fontSize = minOf(27f, 33f / scale).sp,
                        lineHeight = minOf(33f, 40f / scale).sp,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            MenuButton(menu)
        }
        Box(
            Modifier.align(Alignment.Center).padding(top = (108.dp + diameter - maxHeight).coerceAtLeast(0.dp)),
        ) {
            SessionButton(state, diameter, act, menu)
        }
    }
}

@Composable
private fun MenuButton(menu: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val label = stringResource(R.string.home_menu)
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .onFocusChanged { focused = it.isFocused }
            .then(if (focused) Modifier.border(2.dp, cream, CircleShape) else Modifier)
            .clickable(role = Role.Button, onClick = menu)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp, 12.dp)) {
            for (i in 0..2) {
                val y = size.height * i / 2
                drawLine(mist, Offset(0f, y), Offset(size.width, y), 1.8.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

// A retained accessibility action must call the handler offered when it was read.
// The default clickable semantics can dispatch to the same node's newer handler.
internal fun Modifier.sessionClick(action: () -> Unit): Modifier =
    semantics {
        onClick {
            action()
            true
        }
    }.clickable(role = Role.Button, onClick = action)

@Composable
private fun SessionButton(
    state: HomeUiState,
    diameter: Dp,
    act: (HomeAction) -> Unit,
    menu: () -> Unit,
) {
    val action = state.primaryAction
    val label = stringResource(action.label)
    val plan = state.plan
    val summary =
        state.active?.message ?: stringResource(
            R.string.home_start_summary,
            plan.mode.name.titleCase(),
            sessionLengthLabel(plan.duration),
        )
    var focused by remember { mutableStateOf(false) }
    Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension * .84f
            drawCircle(Brush.radialGradient(listOf(peach.copy(.55f), peach.copy(0f)), radius = radius), radius)
        }
        Box(
            Modifier
                .fillMaxSize()
                .border(if (focused) 4.dp else 1.dp, if (focused) ink else cream, CircleShape)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(cream, peach)))
                .onFocusChanged { focused = it.isFocused }
                .sessionClick(state.primaryClick(act, menu))
                .clearAndSetSemantics {
                    contentDescription = label
                    stateDescription = summary
                },
            contentAlignment = Alignment.Center,
        ) {
            val active = state.active
            if (active == null) {
                val scale = LocalDensity.current.fontScale
                val type = minOf(32f, diameter.value * .22f, diameter.value * .285f / scale)
                Text(
                    stringResource(R.string.home_start),
                    color = ink,
                    fontSize = type.sp,
                    lineHeight = (type * 1.2f).sp,
                    fontWeight = FontWeight.SemiBold,
                )
            } else {
                Canvas(Modifier.fillMaxSize().padding(7.dp)) {
                    drawArc(
                        ink.copy(alpha = .7f),
                        -90f,
                        360f * active.positionMs / active.plan.length,
                        false,
                        style = Stroke(3.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
                Canvas(Modifier.size(diameter * .22f)) {
                    val d = size.minDimension
                    when (action) {
                        PrimaryAction.STOP -> drawRoundRect(ink, cornerRadius = CornerRadius(.16f * d))
                        PrimaryAction.RESUME ->
                            drawPath(
                                Path().apply {
                                    moveTo(d * .17f, 0f)
                                    lineTo(d, d * .5f)
                                    lineTo(d * .17f, d)
                                    close()
                                },
                                ink,
                            )
                        PrimaryAction.REVIEW -> {
                            drawCircle(ink, style = Stroke(d * .08f))
                            drawLine(
                                ink,
                                center.copy(y = .25f * d),
                                center.copy(y = .55f * d),
                                d * .1f,
                                StrokeCap.Round,
                            )
                            drawCircle(ink, d * .06f, center.copy(y = .75f * d))
                        }
                        PrimaryAction.START -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun CoveMark() {
    Canvas(Modifier.size(26.dp)) {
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
}
