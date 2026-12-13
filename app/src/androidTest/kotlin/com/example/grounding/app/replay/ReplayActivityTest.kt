package com.example.grounding.app.replay

import android.content.ComponentName
import android.content.Context
import android.content.pm.ShortcutManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.grounding.app.GroundingApplication
import com.example.grounding.app.R
import com.example.grounding.core.model.SoundMode
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReplayActivityTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as GroundingApplication

    @After
    fun stop() {
        instrumentation.runOnMainSync { app.coordinator.dispatch(InterventionEvent.Stop) }
    }

    private fun launch(): ActivityScenario<ReplayActivity> {
        val shortcut =
            app.getSystemService(ShortcutManager::class.java).manifestShortcuts.single {
                it.id == "cove_synthetic_replay"
            }
        val intent = requireNotNull(shortcut.intent)
        val target = ComponentName(app, ReplayActivity::class.java)
        assertEquals(target, intent.component)
        assertFalse(app.packageManager.getActivityInfo(target, 0).exported)
        return ActivityScenario.launch(intent)
    }

    @Test
    fun controlsNeverStartASession() {
        launch().use {
            for (example in listOf(Example.ROUTINE, Example.WALK, Example.MISSING)) {
                tap(example.title)
                find(app.getString(R.string.replay_none))
                assertEquals(InterventionState.Idle, app.coordinator.state.value)
                tap(R.string.replay_select)
            }
            tap(R.string.replay_match)
            find(app.getString(R.string.replay_false))
            tap(R.string.replay_dismiss)
            find(app.getString(R.string.replay_intro))
            assertEquals(InterventionState.Idle, app.coordinator.state.value)
        }
    }

    @Test
    fun cancellingAndDismissingCannotLeaveAStartBehind() {
        launch().use {
            tap(R.string.replay_shift)
            tap(R.string.replay_cancel)
            find(app.getString(R.string.replay_intro))
            tap(R.string.replay_shift)
            find(app.getString(R.string.replay_headline))
            tap(R.string.replay_dismiss)
            find(app.getString(R.string.replay_intro))
            assertEquals(InterventionState.Idle, app.coordinator.state.value)
        }
    }

    @Test
    fun onlyAForegroundStartTapOpensTheSavedSilentSession() {
        val options = app.getSharedPreferences("cove-options", Context.MODE_PRIVATE)
        val old = options.all
        options.edit().putString("mode", "SILENT").putInt("length", 30).putFloat("gain", 0.22f).apply()
        try {
            launch().use {
                tap(R.string.replay_shift)
                find(app.getString(R.string.replay_headline))
                assertEquals(InterventionState.Idle, app.coordinator.state.value)
                tap(R.string.replay_start)
                val stop = find("Stop session")
                val active = app.coordinator.state.value as InterventionState.Active
                assertEquals(SoundMode.SILENT, active.plan.mode)
                assertEquals(30, active.plan.duration)
                assertEquals(0.22f, active.plan.gain)
                assertFalse(active.plan.voice)
                assertTrue(stop.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                find("Start session")
                assertEquals(InterventionState.Idle, app.coordinator.state.value)
            }
        } finally {
            val restore = options.edit()
            for (key in listOf("mode", "length", "gain")) {
                when (val value = old[key]) {
                    is String -> restore.putString(key, value)
                    is Int -> restore.putInt(key, value)
                    is Float -> restore.putFloat(key, value)
                    null -> restore.remove(key)
                }
            }
            restore.apply()
        }
    }

    private fun tap(label: Int) {
        var node = find(app.getString(label))
        while (!node.isClickable) node = requireNotNull(node.parent)
        assertTrue(node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

    private fun find(label: String): AccessibilityNodeInfo {
        fun search(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            if (node == null) return null
            if (node.isVisibleToUser && node.packageName == app.packageName &&
                (node.text?.toString() == label || node.contentDescription?.toString() == label)
            ) {
                return node
            }
            for (i in 0 until node.childCount) search(node.getChild(i))?.let { return it }
            return null
        }

        val deadline = SystemClock.uptimeMillis() + 10000
        while (SystemClock.uptimeMillis() < deadline) {
            search(instrumentation.uiAutomation.rootInActiveWindow)?.let { return it }
            SystemClock.sleep(100)
        }
        throw AssertionError("No visible control or text for $label")
    }
}
