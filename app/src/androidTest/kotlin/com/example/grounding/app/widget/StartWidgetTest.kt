package com.example.grounding.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.widget.FrameLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.grounding.app.GroundingApplication
import com.example.grounding.app.MainActivity
import com.example.grounding.app.R
import com.example.grounding.core.model.Anchor
import com.example.grounding.core.model.CovePlan
import com.example.grounding.core.model.SoundMode
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import com.example.grounding.engine.intervention.InterventionState.Active
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StartWidgetTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as GroundingApplication

    @Test
    fun widgetIsPrivateAndHasNoPeriodicUpdates() {
        val provider = ComponentName(app, StartWidget::class.java)
        val alias = ComponentName(app, "com.example.grounding.app.TileStart")
        assertFalse(app.packageManager.getReceiverInfo(provider, 0).exported)
        assertFalse(app.packageManager.getActivityInfo(alias, 0).exported)
        val info =
            AppWidgetManager
                .getInstance(app)
                .getInstalledProvidersForPackage(app.packageName, Process.myUserHandle())
                .single { it.provider == provider }
        assertEquals(AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, info.widgetCategory)
        assertEquals(0, info.updatePeriodMillis)
        assertEquals(R.layout.start_widget, info.initialLayout)
    }

    @Test
    fun startActionIsAnImmutableActivityIntentForThePrivateAlias() {
        startWidgetViews(app)
        val action =
            PendingIntent.getActivity(
                app,
                R.layout.start_widget,
                Intent().setClassName(app, "com.example.grounding.app.TileStart"),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
        assertEquals(app.packageName, requireNotNull(action).creatorPackage)
        if (Build.VERSION.SDK_INT >= 31) assertTrue(action.isImmutable)
    }

    @Test
    fun silentWidgetTapUsesSavedSettingsAndDoesNotRestart() = checkStart(SoundMode.SILENT)

    @Test
    fun tapsWidgetTapUsesSavedSettingsAndDoesNotRestart() = checkStart(SoundMode.TAPS)

    private fun checkStart(mode: SoundMode) {
        val options = app.getSharedPreferences("cove-options", Context.MODE_PRIVATE)
        val original = options.all
        val keys = listOf("length", "mode", "anchor", "gain", "taps", "voice")
        val plan = CovePlan(30, mode, Anchor.COLOR, gain = 0.25f)
        val coordinator = app.coordinator
        val views = startWidgetViews(app)
        // Save a new choice after the widget was rendered. Never put voice consent in the action.
        options
            .edit()
            .putInt("length", plan.duration)
            .putString("mode", mode.name)
            .putString("anchor", plan.anchor.name)
            .putFloat("gain", plan.gain)
            .putBoolean("taps", plan.taps)
            .putBoolean("voice", true)
            .apply()
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                fun tap() {
                    scenario.onActivity { activity ->
                        val widget = views.apply(activity, FrameLayout(activity))
                        assertEquals(app.getString(R.string.tile_label), widget.contentDescription)
                        assertTrue(widget.performClick())
                    }
                    instrumentation.waitForIdleSync()
                }

                fun runningAfter(position: Long): Active =
                    runBlocking {
                        withTimeout(10000) {
                            coordinator.state.first { it is Active && !it.paused && it.positionMs > position } as Active
                        }
                    }

                assertEquals(InterventionState.Idle, coordinator.state.value)
                tap()
                val first = runningAfter(0)
                assertEquals(plan, first.plan)
                tap()
                val second = runningAfter(first.positionMs + 250)
                assertEquals(first.sessionId, second.sessionId)
                assertEquals(plan, second.plan)
            }
        } finally {
            instrumentation.runOnMainSync { coordinator.dispatch(InterventionEvent.Stop) }
            val restore = options.edit()
            for (key in keys) {
                when (val value = original[key]) {
                    is String -> restore.putString(key, value)
                    is Int -> restore.putInt(key, value)
                    is Float -> restore.putFloat(key, value)
                    is Boolean -> restore.putBoolean(key, value)
                    null -> restore.remove(key)
                }
            }
            // The runner can exit before an asynchronous write restores the original options.
            assertTrue(restore.commit())
        }
    }
}
