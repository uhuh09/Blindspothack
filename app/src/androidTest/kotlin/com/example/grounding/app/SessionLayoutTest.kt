package com.example.grounding.app

import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.grounding.core.designsystem.theme.GroundingTheme
import com.example.grounding.core.model.Anchor
import com.example.grounding.core.model.CovePlan
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import com.example.grounding.feature.home.Fold
import com.example.grounding.feature.home.HomeAction
import com.example.grounding.feature.home.HomeRoute
import com.example.grounding.feature.home.HomeScreen
import com.example.grounding.feature.home.HomeUiState
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.FutureTask
import kotlin.math.roundToInt

/** Render the actual Home and Support controls. No audio, preferences, dialer or messaging actions. */
@OptIn(ExperimentalComposeUiApi::class)
@RunWith(AndroidJUnit4::class)
class SessionLayoutTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as GroundingApplication
    private lateinit var root: RootForTest
    private lateinit var pane: Rect
    private var scale = 1f

    private fun <T> onMain(block: () -> T): T {
        val task = FutureTask { block() }
        instrumentation.runOnMainSync(task)
        return task.get()
    }

    private fun render(
        width: Int,
        height: Int,
        font: Float = 2f,
        folds: List<Fold> = emptyList(),
        direction: LayoutDirection = LayoutDirection.Ltr,
        expected: Rect = Rect(0f, 0f, width.toFloat(), height.toFloat()),
        screen: @Composable (Modifier, List<Fold>) -> Unit = { modifier, panes -> HomeRoute(modifier, panes) },
        exercise: () -> Unit,
    ) {
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        BoxWithConstraints(
                            Modifier.fillMaxSize().safeDrawingPadding(),
                            contentAlignment = Alignment.Center,
                        ) {
                            val density =
                                minOf(
                                    1f,
                                    constraints.maxWidth.toFloat() / width,
                                    constraints.maxHeight.toFloat() / height,
                                )
                            val scaled =
                                folds.map {
                                    Fold((it.low * density).roundToInt(), (it.high * density).roundToInt(), it.vertical)
                                }
                            val owner = LocalView.current as RootForTest
                            SideEffect {
                                root = owner
                                scale = density
                            }
                            CompositionLocalProvider(
                                LocalDensity provides Density(density, font),
                                LocalLayoutDirection provides direction,
                            ) {
                                GroundingTheme(darkTheme = true) {
                                    screen(
                                        Modifier.requiredSize(width.dp, height.dp).onGloballyPositioned {
                                            val window = it.boundsInRoot()
                                            pane =
                                                Rect(
                                                    window.left + expected.left * density,
                                                    window.top + expected.top * density,
                                                    window.left + expected.right * density,
                                                    window.top + expected.bottom * density,
                                                )
                                        },
                                        scaled,
                                    )
                                }
                            }
                        }
                    }
                }
                waitFor("Start") { ::root.isInitialized && ::pane.isInitialized && find("Start session") != null }
                onMain { control("Start session") }
                exercise()
            }
        } finally {
            onMain { app.coordinator.dispatch(InterventionEvent.Stop) }
        }
    }

    private fun nodes(merged: Boolean = true) = root.semanticsOwner.getAllSemanticsNodes(merged)

    private fun SemanticsNode.hasLabel(label: String) =
        config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true ||
            config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true

    private fun find(label: String) =
        nodes().singleOrNull {
            it.hasLabel(
                label,
            ) && SemanticsActions.OnClick in it.config
        }

    private fun waitFor(
        label: String,
        ready: () -> Boolean,
    ) {
        val deadline = SystemClock.elapsedRealtime() + 4000
        while (!onMain(ready)) {
            check(SystemClock.elapsedRealtime() < deadline) { "Timed out waiting for $label" }
            SystemClock.sleep(40)
        }
    }

    private fun control(label: String): SemanticsNode {
        val node = checkNotNull(find(label)) { "Missing $label" }
        check(node.config.getOrNull(SemanticsProperties.Role) == Role.Button) { "$label has no button role" }
        check(SemanticsProperties.Disabled !in node.config) { "$label is disabled" }
        val box = node.boundsInRoot
        Log.i("LayoutCheck", "$label $box size=${node.size}")
        check(box.width >= 48 * scale - 1 && box.height >= 48 * scale - 1) { "$label $box too small" }
        check(pane.inflate(2f).contains(box.topLeft) && pane.inflate(2f).contains(box.bottomRight)) {
            "$label $box outside $pane"
        }
        return node
    }

    private fun labelLayout(label: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        val text = nodes(false).single { it.hasLabel(label) && SemanticsActions.GetTextLayoutResult in it.config }
        check(text.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results) == true)
        val layout = results.single()
        val last = layout.lineCount - 1
        val button = checkNotNull(find(label)).boundsInRoot
        Log.i("LayoutCheck", "$label lines=${layout.lineCount} size=${layout.size}")
        // Centered text may have an offset. Check the complete line and its placement in the button.
        check(
            layout.getLineEnd(last) == label.length &&
                layout.getLineBottom(last) <= layout.size.height + 1 &&
                (0..last).all {
                    val left = layout.getLineLeft(it)
                    val right = layout.getLineRight(it)
                    right - left <= layout.size.width + 1 &&
                        text.positionInRoot.x + left >= button.left - 1 &&
                        text.positionInRoot.x + right <= button.right + 1
                },
        ) { "$label at ${text.positionInRoot} clipped in $button" }
        return layout
    }

    private fun press(label: String) {
        val safeActions =
            setOf(
                "Menu", "Pause", "Support", "Back", "Done", "How it works", "Stop session",
                "Resume session", "Next", "Settings",
            )
        check(label in safeActions)
        waitFor(label) { find(label) != null }
        onMain { check(control(label).config[SemanticsActions.OnClick].action?.invoke() == true) }
    }

    private fun scrollTo(label: String) {
        waitFor(label) { find(label) != null }
        onMain {
            val node = checkNotNull(find(label))
            val scroll = nodes().single { SemanticsActions.ScrollBy in it.config }
            val bounds = scroll.boundsInRoot
            Log.i("LayoutCheck", "scroll $label viewport=$bounds pos=${node.positionInRoot} size=${node.size}")
            check(bounds.height >= 48 * scale - 1) { "$label scroll area is only $bounds" }
            if (node.boundsInRoot.height >= minOf(bounds.height, node.size.height.toFloat()) - 1) return@onMain
            val dy = node.positionInRoot.y - bounds.top
            check(scroll.config[SemanticsActions.ScrollBy].action?.invoke(0f, dy) == true)
        }
        waitFor("scroll to $label") {
            val node = find(label) ?: return@waitFor false
            val scroll = nodes().single { SemanticsActions.ScrollBy in it.config }
            node.boundsInRoot.height >= minOf(scroll.boundsInRoot.height, node.size.height.toFloat()) - 1
        }
    }

    private fun startSilent(plan: CovePlan = CovePlan()) {
        onMain {
            app.coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.SILENT, InitiationSource.APP, plan))
        }
        waitFor("Stop") { find("Stop session") != null }
        onMain { control("Stop session") }
        press("Menu")
    }

    private fun stopAfterPause() {
        startSilent()
        scrollTo("Pause")
        onMain { check(labelLayout("Pause").lineCount == 1) }
        press("Pause")
        waitFor("Resume") { find("Resume") != null }
        onMain { check((app.coordinator.state.value as InterventionState.Active).paused) }
        press("Done")
        press("Resume session")
        waitFor("playing") { find("Stop session") != null }
        press("Menu")
        waitFor("Pause") { find("Pause") != null }
        press("Stop session")
        waitFor("idle") { find("Start session") != null && app.coordinator.state.value == InterventionState.Idle }
    }

    private fun checkSupport() {
        startSilent()
        scrollTo("Support")
        press("Support")
        waitFor("Back") { find("Back") != null }
        onMain { check((app.coordinator.state.value as InterventionState.Active).paused) }
        for (label in listOf("Call 988", "Text 988", "Text 686868", "Text 741741")) {
            scrollTo(label)
            onMain {
                control(label) // Inspect only. Contact actions are never invoked.
                val layout = labelLayout(label)
                check(
                    layout.lineCount <= 2 &&
                        layout.getLineForOffset(label.indexOf(' ') + 1) == layout.getLineForOffset(label.lastIndex),
                ) {
                    "$label breaks across ${layout.lineCount} lines or overflows ${layout.size}"
                }
            }
        }
        scrollTo("Back")
        press("Back")
        waitFor("paused menu") { find("Resume") != null }
        press("Stop session")
        waitFor("idle") { find("Start session") != null }
    }

    @Test
    fun choosingFeetBeforeRedrawKeepsTheNewVolume() {
        // Hold the displayed settings still and use the actual callbacks from that single frame.
        var latest = CovePlan()
        val edit: (HomeAction) -> Unit = { latest = (it as HomeAction.Change).update(latest) }
        render(360, 720, font = 1f, screen = { modifier, _ -> HomeScreen(HomeUiState(), edit, modifier) }) {
            press("Menu")
            press("Settings")
            waitFor("Feet") { find("Feet") != null }
            onMain {
                val slider = nodes().single { SemanticsActions.SetProgress in it.config }
                val chooseFeet = control("Feet").config[SemanticsActions.OnClick].action
                check(slider.config[SemanticsActions.SetProgress].action?.invoke(0.24f) == true)
                check(chooseFeet?.invoke() == true)
                assertEquals(CovePlan(gain = 0.24f, anchor = Anchor.FEET), latest)
            }
        }
    }

    @Test
    fun scrolledMenuKeepsTheFullStopTargetForAccessibility() =
        render(297, 602) {
            startSilent()
            waitFor("Pause") { find("Pause") != null }
            // Leave the first menu row partially scrolled behind the fixed controls.
            onMain {
                val scroll = nodes().single { SemanticsActions.ScrollBy in it.config }
                check(scroll.config[SemanticsActions.ScrollBy].action?.invoke(0f, 135f * scale) == true)
            }
            waitFor("Support under header") {
                val support = checkNotNull(find("Support"))
                support.boundsInRoot.height < support.size.height / 2f
            }
            press("Pause")
            waitFor("Resume") { find("Resume") != null }
            val automation = instrumentation.uiAutomation
            automation.waitForIdle(200, 4000)
            if (Build.VERSION.SDK_INT >= 33) automation.clearCache()

            // Compose bounds can look correct while Android exposes only a slice to accessibility services.
            fun stopButton(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
                if (node == null) return null
                if (node.packageName == app.packageName && node.contentDescription == "Stop session" &&
                    node.isClickable && node.isEnabled && node.isVisibleToUser
                ) {
                    return node
                }
                for (i in 0 until node.childCount) stopButton(node.getChild(i))?.let { return it }
                return null
            }

            val stop = checkNotNull(stopButton(automation.rootInActiveWindow)) { "No accessible Stop" }
            val bounds = android.graphics.Rect().also { stop.getBoundsInScreen(it) }
            Log.i("LayoutCheck", "Accessibility Stop $bounds")
            check(minOf(bounds.width(), bounds.height()) >= 48 * scale - 1) { "Clipped Stop target $bounds" }
            check(stop.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            waitFor("idle") { app.coordinator.state.value == InterventionState.Idle && find("Start session") != null }
        }

    @Test
    fun aboutReturnsToPausedMenu() =
        render(200, 180) {
            startSilent()
            scrollTo("How it works")
            press("How it works")
            waitFor("About") { find("Menu") != null && find("Done") != null }
            onMain {
                check((app.coordinator.state.value as InterventionState.Active).paused)
                control("Done")
                check(labelLayout("Done").lineCount == 1) { "Done wraps within the fixed header" }
                check(labelLayout("Menu").lineCount == 1) { "Menu wraps within the fixed header" }
            }
            press("Menu")
            waitFor("paused menu") { find("Resume") != null }
            press("Stop session")
            waitFor("idle") { app.coordinator.state.value == InterventionState.Idle && find("Start session") != null }
        }

    @Test
    fun nextShowsSelectedColorCueAndStopStaysReachable() =
        render(297, 580, font = 1.5f) {
            startSilent(CovePlan(duration = 30, anchor = Anchor.COLOR))
            scrollTo("Next")
            press("Next")
            waitFor("second cue") { nodes().any { it.hasLabel("Find a color.") } }
            onMain { check((app.coordinator.state.value as InterventionState.Active).step == 1) }
            press("Stop session")
            waitFor("idle") { app.coordinator.state.value == InterventionState.Idle && find("Start session") != null }
        }

    // Capture the actual action published by Compose before the node is updated in place.
    private fun retain(label: String): () -> Boolean {
        waitFor(label) { find(label) != null }
        return onMain { checkNotNull(control(label).config[SemanticsActions.OnClick].action) }
    }

    private fun silentStart() = InterventionEvent.ManualStart(GroundingProfile.SILENT, InitiationSource.APP, CovePlan())

    private fun replaceAndPause() {
        onMain {
            app.coordinator.dispatch(InterventionEvent.Stop)
            app.coordinator.dispatch(silentStart())
            app.coordinator.dispatch(InterventionEvent.Pause)
        }
    }

    @Test
    fun retainedHomeStopEndsPausedExerciseWithoutResuming() =
        render(360, 720, font = 1f) {
            onMain { app.coordinator.dispatch(silentStart()) }
            val stop = retain("Stop session")
            onMain { app.coordinator.dispatch(InterventionEvent.Pause) }
            waitFor("paused") { find("Resume session") != null }
            onMain {
                check(stop())
                check(app.coordinator.state.value == InterventionState.Idle)
            }
            waitFor("idle") { find("Start session") != null }
        }

    @Test
    fun retainedHomeStopDoesNotEndReplacement() =
        render(360, 720, font = 1f) {
            onMain { app.coordinator.dispatch(silentStart()) }
            val stop = retain("Stop session")
            replaceAndPause()
            press("Resume session")
            waitFor("playing again") { find("Stop session") != null }
            onMain {
                val revision = app.coordinator.playbackRevision
                check(stop())
                check(app.coordinator.playbackRevision == revision)
                check(!(app.coordinator.state.value as InterventionState.Active).paused)
            }
            press("Stop session")
            waitFor("idle") { find("Start session") != null }
        }

    @Test
    fun retainedMenuActionsLeavePausedReplacementAndItsMenuAlone() =
        render(360, 720, font = 1f) {
            startSilent()
            press("Pause")
            val resume = retain("Resume")
            val stop = retain("Stop session")
            onMain { check(resume()) }
            waitFor("playing") { find("Pause") != null }
            replaceAndPause()
            waitFor("paused replacement") { find("Resume") != null }
            onMain {
                val paused = app.coordinator.state.value as InterventionState.Active
                check(paused.paused)
                check(resume())
                check(app.coordinator.state.value === paused)
                check(stop())
                check(app.coordinator.state.value === paused)
            }
            instrumentation.waitForIdleSync()
            onMain { control("Resume") }
            press("Stop session")
            waitFor("idle") { find("Start session") != null }
        }

    @Test fun narrowMenu() = render(215, 180) { stopAfterPause() }

    @Test fun narrowSupport() = render(215, 600) { checkSupport() }

    @Test fun smallestSupport() = render(200, 400) { checkSupport() }

    @Test fun largeTextSupport() = render(297, 580) { checkSupport() }

    @Test
    fun tabletop() =
        render(
            680,
            400,
            folds = listOf(Fold(190, 195, false)),
            expected = Rect(0f, 205f, 680f, 400f),
        ) { stopAfterPause() }

    @Test
    fun bookFromRight() =
        render(
            760,
            640,
            folds = listOf(Fold(270, 285, true)),
            direction = LayoutDirection.Rtl,
            expected = Rect(295f, 0f, 760f, 640f),
        ) {
            stopAfterPause()
        }

    @Test
    fun trifold() =
        render(
            695,
            500,
            folds = listOf(Fold(225, 230, true), Fold(465, 470, true)),
            expected = Rect(240f, 0f, 455f, 500f),
        ) {
            stopAfterPause()
        }

    @Test fun shortSupport() = render(215, 180) { checkSupport() }

    @Test fun smallestMenu() = render(200, 180) { stopAfterPause() }

    @Test fun largeLandscape() = render(700, 280) { checkSupport() }

    @Test
    fun upperFoldSupport() =
        render(
            640,
            480,
            folds = listOf(Fold(268, 281, false)),
            expected = Rect(0f, 0f, 640f, 258f),
        ) {
            checkSupport()
        }

    @Test
    fun foldedSupportFromRight() =
        render(
            695,
            500,
            folds = listOf(Fold(225, 230, true), Fold(465, 470, true)),
            direction = LayoutDirection.Rtl,
            expected = Rect(240f, 0f, 455f, 500f),
        ) {
            checkSupport()
        }

    @Test fun wide() = render(980, 420, font = 1f) { checkSupport() }
}
