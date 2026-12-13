package com.example.grounding.app.service

import android.app.KeyguardManager
import android.os.Bundle
import android.os.UserManager
import android.widget.Button
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.example.grounding.app.R
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState.Active
import com.example.grounding.feature.home.savedCovePlan
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Android 15+ playback control. Stop stays available until the system player takes over. */
@AndroidEntryPoint
internal class LockedPlayActivity : ComponentActivity() {
    @Inject lateinit var coordinator: InterventionCoordinator

    @Inject lateinit var lockedStart: LockedStart
    private var attempted = false
    private var session: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            finish()
            return
        }
        setContentView(
            Button(this).apply {
                setText(R.string.playback_stop)
                setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_cove_sun, 0, 0, 0)
                setOnClickListener {
                    val active = coordinator.state.value as? Active
                    if (active != null && active.sessionId == session) coordinator.dispatch(InterventionEvent.Stop)
                    finish()
                }
            },
        )
    }

    override fun onPostResume() {
        super.onPostResume()
        if (attempted || isFinishing) return
        attempted = true
        val locked =
            getSystemService(KeyguardManager::class.java).isKeyguardLocked &&
                getSystemService(UserManager::class.java).isUserUnlocked
        session = lockedStart.consume(intent.identifier, locked) { savedCovePlan(this) }
        if (session == null) {
            finish()
            return
        }
        lifecycleScope.launch {
            coordinator.state.first {
                it !is Active || it.sessionId != session || it.paused || it.positionMs > 0
            }
            finish()
        }
    }
}
