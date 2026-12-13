package com.example.grounding.app

import android.app.Application
import com.example.grounding.app.service.SessionRuntimeBridge
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class GroundingApplication : Application() {
    @Inject
    lateinit var sessionRuntimeBridge: SessionRuntimeBridge

    override fun onCreate() {
        super.onCreate()
        sessionRuntimeBridge.start()
    }
}
