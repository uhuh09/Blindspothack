package com.example.grounding.app.service

import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.ParcelFileDescriptor
import android.widget.FrameLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.example.grounding.app.GroundingApplication
import com.example.grounding.app.MainActivity
import com.example.grounding.app.R
import com.example.grounding.app.widget.startWidgetViews
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import com.example.grounding.engine.intervention.InterventionState.Active
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Opt in only on the disposable, muted API 35 image. Exercises actual notification PendingIntents. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 35)
class PlaybackLifecycleTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as GroundingApplication
    private val coordinator get() = app.coordinator
    private val notifications get() = app.getSystemService(NotificationManager::class.java)
    private val active get() = coordinator.state.value as? Active
    private val card get() = notifications.activeNotifications.singleOrNull { it.id == 341 }?.notification
    private val pause get() = app.getString(R.string.playback_pause)
    private val play get() = app.getString(R.string.playback_play)
    private val stop get() = app.getString(R.string.playback_stop)

    @Before
    fun requireDisposableImage() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("coveControls") == "true")
        assertEquals(35, Build.VERSION.SDK_INT)

        fun property(name: String): String {
            val result = instrumentation.uiAutomation.executeShellCommand("getprop $name")
            return ParcelFileDescriptor.AutoCloseInputStream(result).bufferedReader().use { it.readText().trim() }
        }
        assertEquals("1", property("ro.kernel.qemu"))
        assertEquals("CoveControlsQA", property("ro.boot.qemu.avd_name"))
        assertTrue(app.getSharedPreferences("cove-options", 0).all.isEmpty())
    }

    private fun until(
        description: String,
        condition: () -> Boolean,
    ) {
        val reached =
            runBlocking {
                withTimeoutOrNull(8000) {
                    while (!condition()) delay(40)
                    true
                }
            }
        assertTrue("Timed out waiting for $description", reached == true)
    }

    private fun controls(vararg titles: String): Notification {
        until(titles.joinToString()) { card?.actions?.map { it.title.toString() } == titles.toList() }
        return requireNotNull(card)
    }

    private fun tileIntent() =
        Intent()
            .setClassName(app, "com.example.grounding.app.TileStart")
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )

    private fun withPlayback(check: (ActivityScenario<MainActivity>) -> Unit) {
        try {
            ActivityScenario.launch<MainActivity>(tileIntent()).use { scenario ->
                until("initial progress") { (active?.positionMs ?: 0) > 0 }
                controls(pause, stop)
                check(scenario)
            }
        } finally {
            instrumentation.runOnMainSync { coordinator.dispatch(InterventionEvent.Stop) }
            until("notification removal") { card == null }
        }
    }

    @Test
    fun widgetResumesOnceAfterRecreationAndCannotBypassReview() =
        withPlayback { scenario ->
            val views = startWidgetViews(app)

            fun tap() {
                // A widget click sends a PendingIntent. Wait for actual delivery before Stop.
                val resumed = CountDownLatch(1)
                val monitor = ActivityLifecycleMonitorRegistry.getInstance()
                val callback =
                    ActivityLifecycleCallback { activity, stage ->
                        if (activity is MainActivity && stage == Stage.RESUMED) resumed.countDown()
                    }
                monitor.addLifecycleCallback(callback)
                try {
                    scenario.onActivity { assertTrue(views.apply(it, FrameLayout(it)).performClick()) }
                    assertTrue("Widget delivery", resumed.await(8, TimeUnit.SECONDS))
                    awaitFrames(scenario)
                } finally {
                    monitor.removeLifecycleCallback(callback)
                }
            }

            controls(pause, stop).actions.first().actionIntent.send()
            controls(play, stop)
            val paused = requireNotNull(active)
            scenario.recreate()
            tap()
            controls(pause, stop)
            until("widget progress") { (active?.positionMs ?: 0) > paused.positionMs }
            val resumed = requireNotNull(active)
            assertNotEquals(paused.sessionId, resumed.sessionId)
            tap()
            until("same playback after second tap") { (active?.positionMs ?: 0) > resumed.positionMs + 250 }
            assertEquals(resumed.sessionId, active?.sessionId)

            instrumentation.runOnMainSync { coordinator.dispatch(InterventionEvent.RouteLost) }
            val stopOnly = controls(stop)
            val warned = requireNotNull(active)
            tap()
            tap()
            assertEquals(warned, active)
            assertNotNull(active?.message)
            stopOnly.actions.single().actionIntent.send()
            until("Stop after widget taps") { coordinator.state.value == InterventionState.Idle && card == null }
        }

    private fun awaitFrames(scenario: ActivityScenario<MainActivity>) {
        val drawn = CountDownLatch(1)
        scenario.onActivity { activity ->
            val view = activity.window.decorView
            view.postOnAnimation { view.postOnAnimation { view.postOnAnimation { drawn.countDown() } } }
        }
        assertTrue("Activity frames", drawn.await(8, TimeUnit.SECONDS))
        instrumentation.waitForIdleSync()
    }

    @Test
    fun stopAfterWidgetDeliveryBeforeTheNextFrameCancelsResume() =
        withPlayback { scenario ->
            controls(pause, stop).actions.first().actionIntent.send()
            controls(play, stop)
            awaitFrames(scenario)
            val before = coordinator.playbackRevision
            scenario.onActivity {
                instrumentation.callActivityOnNewIntent(it, tileIntent())
                coordinator.dispatch(InterventionEvent.Stop)
            }
            // A queued widget action must not reinterpret the pause as a fresh Start.
            awaitFrames(scenario)
            assertEquals(InterventionState.Idle, coordinator.state.value)
            assertEquals(before + 1, coordinator.playbackRevision)
            until("Stop cleared controls") { card == null }
            // An intentional fresh tap through that same entry must still work.
            scenario.onActivity { instrumentation.callActivityOnNewIntent(it, tileIntent()) }
            until("new deliberate tap") { (active?.positionMs ?: 0) > 0 }
        }

    @Test
    fun repeatedStartAndRecreationDoNotReplayTheLaunch() =
        withPlayback { scenario ->
            val first = requireNotNull(active)
            scenario.onActivity { it.startActivity(tileIntent()) }
            instrumentation.waitForIdleSync()
            scenario.recreate()
            until("continued progress") { (active?.positionMs ?: 0) > first.positionMs }
            assertEquals(first.sessionId, active?.sessionId)
            controls(pause, stop).actions.first().actionIntent.send()
            val pausedCard = controls(play, stop)
            val paused = requireNotNull(active)
            assertTrue(paused.paused)
            scenario.recreate()
            assertEquals(paused, active)
            pausedCard.actions.last().actionIntent.send()
            until("Stop while paused") { coordinator.state.value == InterventionState.Idle && card == null }
            scenario.recreate()
            instrumentation.waitForIdleSync()
            assertEquals(InterventionState.Idle, coordinator.state.value)
        }

    @Test
    fun restoringATileTaskFromHistoryIsNotAnotherTap() {
        val historical = tileIntent().addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        try {
            ActivityScenario.launch<MainActivity>(historical).use { scenario ->
                scenario.onActivity {
                    assertTrue(it.intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0)
                }
                until("restored activity window") {
                    instrumentation.uiAutomation.rootInActiveWindow?.packageName == app.packageName
                }
                instrumentation.waitForIdleSync()
                assertEquals(InterventionState.Idle, coordinator.state.value)
                assertTrue(card == null)
                scenario.onActivity { it.startActivity(tileIntent()) }
                until("fresh tile tap") { (active?.positionMs ?: 0) > 0 }
            }
        } finally {
            instrumentation.runOnMainSync { coordinator.dispatch(InterventionEvent.Stop) }
            until("restored task cleanup") { card == null }
        }
    }

    @Test
    fun notificationActionsCannotRestartOrStopAnotherSession() =
        withPlayback { scenario ->
            val original = controls(pause, stop)
            original.actions.first().actionIntent.send()
            val paused = controls(play, stop)
            val atPause = requireNotNull(active)
            paused.actions.first().actionIntent.send()
            val resumed = controls(pause, stop)
            until("resume in place") { (active?.positionMs ?: 0) > atPause.positionMs }
            assertNotEquals(atPause.sessionId, active?.sessionId)
            assertEquals(controller(original).sessionToken, controller(resumed).sessionToken)
            resumed.actions.last().actionIntent.send()
            until("Stop while playing") { coordinator.state.value == InterventionState.Idle && card == null }
            paused.actions.first().actionIntent.send()
            instrumentation.waitForIdleSync()
            assertEquals(InterventionState.Idle, coordinator.state.value)
            scenario.onActivity { it.startActivity(tileIntent()) }
            val fresh = controls(pause, stop)
            val next = requireNotNull(active)
            original.actions.first().actionIntent.send()
            resumed.actions.last().actionIntent.send()
            until("progress after stale actions") { (active?.positionMs ?: 0) > next.positionMs + 250 }
            assertEquals(next.sessionId, active?.sessionId)
            fresh.actions.last().actionIntent.send()
            until("final teardown") { coordinator.state.value == InterventionState.Idle && card == null }
        }

    @Test
    fun oldMediaControllerCannotPauseAnImmediateReplacement() =
        withPlayback {
            val oldCard = controls(pause, stop)
            val oldController = controller(oldCard)
            // Both events can reach the main thread before the service observes an idle state.
            instrumentation.runOnMainSync {
                coordinator.dispatch(InterventionEvent.Stop)
                coordinator.dispatch(
                    InterventionEvent.ManualStart(GroundingProfile.VOICE_FREE, InitiationSource.QUICK_SETTINGS_TILE),
                )
            }
            val replacement = requireNotNull(active)
            until("new controls") {
                val action = card?.actions?.firstOrNull()?.actionIntent
                action != null && action != oldCard.actions.first().actionIntent
            }
            val newController = controller(controls(pause, stop))
            oldController.transportControls.pause()
            until("replacement still advancing") { (active?.positionMs ?: 0) > 400 || active?.paused == true }
            assertEquals(replacement.sessionId, active?.sessionId)
            assertTrue("Stale media control paused the new session", active?.paused == false)
            assertNotEquals(oldController.sessionToken, newController.sessionToken)
            newController.transportControls.stop()
            until("current Stop") { coordinator.state.value == InterventionState.Idle && card == null }
        }

    private fun controller(notification: Notification): MediaController {
        val token = notification.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
        return MediaController(app, requireNotNull(token))
    }

    @Test
    fun switchingToSilenceRemovesAudioControlsWithoutStoppingTheClock() =
        withPlayback {
            val old = controls(pause, stop)
            instrumentation.runOnMainSync { coordinator.dispatch(InterventionEvent.Quiet) }
            val quiet = requireNotNull(active)
            assertTrue(!quiet.plan.audible)
            until("audio notification removal") { card == null }
            old.actions.first().actionIntent.send()
            old.actions.last().actionIntent.send()
            until("silent progress") { (active?.positionMs ?: 0) > quiet.positionMs + 250 }
            assertEquals(quiet.sessionId, active?.sessionId)
            assertTrue(card == null)
        }

    @Test
    fun completedSessionCannotBeRevivedByAnOutstandingPlay() =
        withPlayback {
            controls(pause, stop).actions.first().actionIntent.send()
            val delayed = controls(play, stop).actions.first().actionIntent
            instrumentation.runOnMainSync { coordinator.dispatch(InterventionEvent.SessionCompleted) }
            until("completed session teardown") { card == null }
            delayed.send()
            instrumentation.waitForIdleSync()
            assertEquals(InterventionState.OutcomeCheck, coordinator.state.value)
            assertTrue(card == null)
        }

    @Test
    fun losingTheServiceDoesNotLeaveAudioPlayingWithoutControls() =
        withPlayback {
            assertTrue(app.stopService(Intent(app, GroundingPlaybackService::class.java)))
            until("media service teardown") { card == null }
            instrumentation.waitForIdleSync()
            val stopped = requireNotNull(active)
            assertTrue("Playback continued without a media service", stopped.paused)
            assertNotNull(stopped.message)
        }

    @Test
    fun interruptionDuringPauseLeavesOnlyStopAndRejectsOldPlay() =
        withPlayback {
            controls(pause, stop).actions.first().actionIntent.send()
            val oldPlay = controls(play, stop).actions.first().actionIntent
            instrumentation.runOnMainSync { coordinator.dispatch(InterventionEvent.Interrupted) }
            val stopOnly = controls(stop)
            val media = controller(stopOnly)
            assertEquals(PlaybackState.ACTION_STOP, requireNotNull(media.playbackState).actions)
            oldPlay.send()
            instrumentation.waitForIdleSync()
            assertTrue(active?.paused == true)
            assertNotNull(active?.message)
            stopOnly.actions.single().actionIntent.send()
            until("Stop during review") { coordinator.state.value == InterventionState.Idle && card == null }
        }
}
