package com.example.grounding.app.service

import com.example.grounding.core.model.UserPreferences
import com.example.grounding.core.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-memory snapshot of non-sensitive user preferences so synchronous
 * engine callbacks ([com.example.grounding.engine.safety.SafetyContextProvider], audio gain lookup,
 * and Quick Settings tile clicks) never block on disk I/O. Defaults resolve in the safe direction.
 */
@Singleton
class PreferencesRuntimeCache
    @Inject
    constructor(
        private val preferencesRepository: UserPreferencesRepository,
    ) {
        private val loadedPreferences = MutableStateFlow<UserPreferences?>(null)

        val currentPreferences: UserPreferences
            get() = loadedPreferences.value ?: UserPreferences()

        val isHistoryEnabled: Boolean
            get() = loadedPreferences.value?.historyEnabled == true

        suspend fun awaitInitialAudioGain(): Float =
            loadedPreferences.filterNotNull().first().initialAudioGain

        private var started = false

        fun start(scope: CoroutineScope) {
            if (started) return
            started = true
            scope.launch {
                preferencesRepository.preferences
                    .retryWhen { cause, _ ->
                        if (cause !is IOException) return@retryWhen false
                        loadedPreferences.value = null
                        delay(1_000L)
                        true
                    }
                    .collect { prefs -> loadedPreferences.value = prefs }
            }
        }
    }
