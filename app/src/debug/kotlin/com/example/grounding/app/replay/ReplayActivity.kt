package com.example.grounding.app.replay

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.grounding.app.GroundingApplication
import com.example.grounding.app.MainActivity
import com.example.grounding.core.designsystem.theme.GroundingTheme
import com.example.grounding.engine.calibration.ReplayFilter.Decision
import com.example.grounding.engine.intervention.InterventionState.Active
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Private debug shortcut. Never restore a pending offer or accept an action supplied by an intent. */
class ReplayActivity : ComponentActivity() {
    private val sessions get() = (application as GroundingApplication).coordinator.state
    private var current by mutableStateOf<Frame?>(null)
    private var job: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                sessions.collect { if (it is Active && !isFinishing) openCove(start = false) }
            }
        }
        setContent {
            GroundingTheme(darkTheme = true) {
                BackHandler(current != null, onBack = ::clear)
                ReplayScreen(current, ::choose, ::clear, ::accept, ::finish)
            }
        }
    }

    private fun choose(example: Example) {
        if (current != null || !canInteract()) return
        job = lifecycleScope.launch { replay(example) { current = it } }
    }

    private fun canInteract() =
        !isFinishing && lifecycle.currentState == Lifecycle.State.RESUMED && sessions.value !is Active

    private fun accept() {
        if (current?.result == Decision.CANDIDATE && canInteract()) openCove(start = true)
    }

    private fun openCove(start: Boolean) {
        clear()
        // Exactly the private Start path used by the Home Screen widget. No stored plan or voice override here.
        val intent = Intent(this, MainActivity::class.java)
        if (start) intent.setClassName(this, "com.example.grounding.app.TileStart")
        intent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
        )
        startActivity(intent)
        finish()
    }

    private fun clear() {
        job?.cancel()
        job = null
        current = null
    }

    override fun onPause() {
        clear()
        super.onPause()
    }
}
