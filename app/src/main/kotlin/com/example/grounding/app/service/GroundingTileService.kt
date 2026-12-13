package com.example.grounding.app.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.UserManager
import android.service.quicksettings.TileService
import android.widget.Toast
import com.example.grounding.app.R
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionState.Active
import com.example.grounding.feature.home.savedCovePlan
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class GroundingTileService : TileService() {
    @Inject lateinit var coordinator: InterventionCoordinator

    @Inject internal lateinit var lockedStart: LockedStart

    @Suppress("DEPRECATION")
    override fun onClick() {
        if (isLocked) {
            playWhileLocked()
            return
        }
        val intent =
            Intent().apply {
                component = ComponentName(packageName, "com.example.grounding.app.TileStart")
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
                )
            }
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 4, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @SuppressLint("StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }

    private fun playWhileLocked() {
        // Never read protected settings before first unlock or queue playback for later.
        if (!getSystemService(UserManager::class.java).isUserUnlocked) return
        val active = coordinator.state.value as? Active
        if (active != null && !active.paused) return
        if (active?.message != null || !(active?.plan ?: savedCovePlan(this)).audible) {
            requestUnlock()
            return
        }
        try {
            // A tile-only foreground service can be denied audio focus on Android 15.
            // Show only the Stop button until system media controls take over.
            if (Build.VERSION.SDK_INT >= 35 && active == null) {
                val intent =
                    Intent(this, LockedPlayActivity::class.java)
                        .setIdentifier(lockedStart.issue())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
                val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT
                startActivityAndCollapse(PendingIntent.getActivity(this, 5, intent, flags))
                return
            }
            val play =
                Intent(this, GroundingPlaybackService::class.java)
                    .setAction(GroundingPlaybackService.LOCKED_TILE)
                    .setIdentifier(active?.sessionId)
            if (active == null) play.putExtra(GroundingPlaybackService.TAP, lockedStart.issue())
            startForegroundService(play)
        } catch (_: IllegalStateException) {
            // Some devices restrict foreground service launches from Quick Settings.
            requestUnlock()
        } catch (_: SecurityException) {
            requestUnlock()
        }
    }

    private fun requestUnlock() = Toast.makeText(this, R.string.playback_open, Toast.LENGTH_SHORT).show()
}
