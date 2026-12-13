package com.example.grounding.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import com.example.grounding.app.MainActivity
import com.example.grounding.app.R
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState.Active
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Private playback service. No external intent can start an exercise. */
@AndroidEntryPoint
class GroundingPlaybackService : Service() {
    @Inject lateinit var coordinator: InterventionCoordinator
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("cove.audio", "Cove playback", NotificationManager.IMPORTANCE_LOW),
        )
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), flags)
        val stop = PendingIntent.getService(this, 1, Intent(this, javaClass).setAction("STOP"), flags)
        val pause = PendingIntent.getService(this, 2, Intent(this, javaClass).setAction("PAUSE"), flags)
        val notification =
            Notification
                .Builder(this, "cove.audio")
                .setSmallIcon(R.drawable.ic_cove_sun)
                .setOngoing(true)
                .setContentTitle("Cove")
                .setContentText("Chimes")
                .setContentIntent(open)
                .addAction(Notification.Action.Builder(null, "Pause", pause).build())
                .addAction(Notification.Action.Builder(null, "End", stop).build())
                .build()
        startForeground(341, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        scope.launch {
            coordinator.state.collect {
                if (it !is Active || it.paused || !it.plan.audible) stopSelf()
            }
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        when (intent?.action) {
            "STOP" -> coordinator.dispatch(InterventionEvent.Stop)
            "PAUSE" -> coordinator.dispatch(InterventionEvent.Pause)
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        coordinator.dispatch(InterventionEvent.Stop)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
