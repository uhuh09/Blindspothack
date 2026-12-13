package com.example.grounding.app

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Verify the real activity, including the surfaces that used to replace Start after playback. */
@RunWith(AndroidJUnit4::class)
class QuietHomeTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as GroundingApplication

    @Test
    fun onlyMenuAndOnePrimaryActionAppearOutsideTheMenu() {
        fun send(event: InterventionEvent) {
            instrumentation.runOnMainSync { app.coordinator.dispatch(event) }
        }

        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                checkScreen("Start session")
                // Exercise playback without changing saved choices or sending audio to the device.
                send(InterventionEvent.ManualStart(GroundingProfile.SILENT, InitiationSource.APP))
                checkScreen("Stop session")
                send(InterventionEvent.Pause)
                checkScreen("Resume session")
                send(InterventionEvent.Resume)
                val stop = checkScreen("Stop session")
                assertTrue(stop.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                checkScreen("Start session")
                assertEquals(InterventionState.Idle, app.coordinator.state.value)
                send(InterventionEvent.ManualStart(GroundingProfile.SILENT, InitiationSource.APP))
                checkScreen("Stop session")
                send(InterventionEvent.SessionCompleted)
                checkScreen("Start session")
            }
        } finally {
            send(InterventionEvent.Stop)
        }
    }

    private fun checkScreen(primary: String): AccessibilityNodeInfo {
        val end = SystemClock.elapsedRealtime() + 8000
        var labels = listOf<String>()
        while (SystemClock.elapsedRealtime() < end) {
            val nodes = mutableListOf<AccessibilityNodeInfo>()

            fun visit(node: AccessibilityNodeInfo?) {
                if (node == null) return
                if (node.isVisibleToUser && node.packageName == app.packageName) nodes.add(node)
                for (i in 0 until node.childCount) visit(node.getChild(i))
            }
            visit(instrumentation.uiAutomation.rootInActiveWindow)
            labels = nodes.mapNotNull { (it.contentDescription ?: it.text)?.toString() }
            val buttons = nodes.filter { it.isClickable && it.isEnabled }
            if (labels.sorted() == listOf("Cove", "Menu", primary).sorted() && buttons.size == 2) {
                buttons.firstOrNull { it.contentDescription == primary }?.let { return it }
            }
            SystemClock.sleep(100)
        }
        throw AssertionError("Expected Cove, Menu and $primary only. Found $labels")
    }
}
