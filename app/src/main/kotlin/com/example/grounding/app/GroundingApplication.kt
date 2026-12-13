package com.example.grounding.app

import android.app.Application
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState.Active
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class GroundingApplication : Application() {
    @Inject lateinit var coordinator: InterventionCoordinator

    override fun onCreate() {
        super.onCreate()
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            coordinator.state.map { it is Active && !it.paused }.distinctUntilChanged().collectLatest { playing ->
                while (playing) {
                    delay(45)
                    coordinator.dispatch(InterventionEvent.Tick)
                }
            }
        }
    }
}
