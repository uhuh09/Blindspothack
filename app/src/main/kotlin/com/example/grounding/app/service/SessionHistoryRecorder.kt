package com.example.grounding.app.service

import android.util.Log
import com.example.grounding.core.common.WallClock
import com.example.grounding.core.database.LocalDataDeletion
import com.example.grounding.core.database.LocalHistoryRepository
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.GroundingSessionRecord
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.SafetyEventKind
import com.example.grounding.core.model.SafetyEventRecord
import com.example.grounding.core.model.SessionEndReason
import com.example.grounding.core.model.SessionFeedbackRecord
import com.example.grounding.core.model.SessionOutcome
import com.example.grounding.core.model.TriggerRelevance
import com.example.grounding.engine.intervention.InterventionObserver
import com.example.grounding.engine.safety.AllowedOutput
import com.example.grounding.engine.safety.BlockReason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Serializes coordinator lifecycle callbacks onto a single FIFO channel so encrypted
 * `session_start -> session_end -> feedback` writes execute in strict causal order without
 * blocking the coordinator lock or racing on foreign keys.
 */
@Singleton
class SessionHistoryRecorder(
    private val historyRepository: LocalHistoryRepository,
    private val wallClock: WallClock,
    private val isHistoryEnabled: () -> Boolean,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
    private val reportWriteFailure: () -> Unit = {},
) : InterventionObserver, LocalDataDeletion {
    @Inject
    constructor(
        historyRepository: LocalHistoryRepository,
        wallClock: WallClock,
        preferencesCache: PreferencesRuntimeCache,
    ) : this(
        historyRepository = historyRepository,
        wallClock = wallClock,
        isHistoryEnabled = { preferencesCache.isHistoryEnabled },
        reportWriteFailure = { Log.w("SessionHistoryRecorder", "Local history operation failed") },
    )

    private sealed interface Command {
        data class StartSession(val record: GroundingSessionRecord) : Command

        data class EndSession(
            val sessionId: String,
            val endedAtEpochMs: Long,
            val endReason: SessionEndReason,
            val routeLostEvent: SafetyEventRecord?,
        ) : Command

        data class RecordFeedback(val record: SessionFeedbackRecord) : Command

        data class RecordSafetyEvent(val record: SafetyEventRecord) : Command

        data class DeleteAll(val result: CompletableDeferred<Boolean>) : Command

        data object PruneExpired : Command
    }

    private val commands = Channel<Command>(Channel.UNLIMITED)
    private var started = false

    fun start(scope: CoroutineScope) {
        if (started) return
        started = true
        commands.trySend(Command.PruneExpired)
        scope.launch(ioDispatcher) {
            for (command in commands) {
                try {
                    execute(command)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (command is Command.DeleteAll) command.result.complete(false)
                    reportWriteFailure()
                }
            }
        }
    }

    override suspend fun deleteAllLocalData(): Boolean {
        val result = CompletableDeferred<Boolean>()
        commands.send(Command.DeleteAll(result))
        return result.await()
    }

    private suspend fun execute(command: Command) {
        when (command) {
            is Command.StartSession -> if (isHistoryEnabled()) historyRepository.recordSessionStarted(command.record)
            is Command.EndSession -> {
                historyRepository.recordSessionEnded(
                    sessionId = command.sessionId,
                    endedAtEpochMs = command.endedAtEpochMs,
                    endReason = command.endReason,
                )
                if (isHistoryEnabled()) {
                    command.routeLostEvent?.let { historyRepository.recordSafetyEvent(it) }
                }
            }
            is Command.RecordFeedback -> if (isHistoryEnabled()) historyRepository.recordFeedback(command.record)
            is Command.RecordSafetyEvent -> if (isHistoryEnabled()) historyRepository.recordSafetyEvent(command.record)
            is Command.DeleteAll -> {
                historyRepository.deleteAllLocalData()
                command.result.complete(true)
            }
            Command.PruneExpired -> {
                val cutoff = wallClock.nowEpochMs() - LocalHistoryRepository.PROVISIONAL_DERIVED_RETENTION_MS
                if (cutoff > 0L) historyRepository.pruneOldSafetyEvents(cutoff)
            }
        }
    }

    override fun onSessionStarted(
        sessionId: String,
        profile: GroundingProfile,
        initiationSource: InitiationSource,
        output: AllowedOutput,
    ) {
        if (!isHistoryEnabled()) return
        commands.trySend(
            Command.StartSession(
                GroundingSessionRecord(
                    id = sessionId,
                    startedAtEpochMs = wallClock.nowEpochMs(),
                    profile = profile,
                    initiationSource = initiationSource,
                    usedHapticsOnly = output == AllowedOutput.HAPTICS_ONLY,
                ),
            ),
        )
    }

    override fun onSessionEnded(
        sessionId: String,
        profile: GroundingProfile,
        initiationSource: InitiationSource,
        endReason: SessionEndReason,
    ) {
        val now = wallClock.nowEpochMs()
        val routeLostEvent =
            if (endReason == SessionEndReason.ROUTE_LOST && isHistoryEnabled()) {
                SafetyEventRecord(
                    id = idGenerator(),
                    recordedAtEpochMs = now,
                    kind = SafetyEventKind.ROUTE_LOST,
                    profile = profile,
                    initiationSource = initiationSource,
                    reasonCode = SessionEndReason.ROUTE_LOST.name,
                )
            } else {
                null
            }
        commands.trySend(
            Command.EndSession(
                sessionId = sessionId,
                endedAtEpochMs = now,
                endReason = endReason,
                routeLostEvent = routeLostEvent,
            ),
        )
    }

    override fun onOutcomeSubmitted(
        sessionId: String,
        outcome: SessionOutcome,
        triggerRelevance: TriggerRelevance,
    ) {
        if (!isHistoryEnabled()) return
        commands.trySend(
            Command.RecordFeedback(
                SessionFeedbackRecord(
                    sessionId = sessionId,
                    recordedAtEpochMs = wallClock.nowEpochMs(),
                    outcome = outcome,
                    triggerRelevance = triggerRelevance,
                ),
            ),
        )
    }

    override fun onInterventionBlocked(
        profile: GroundingProfile,
        initiationSource: InitiationSource,
        reason: BlockReason,
    ) {
        if (!isHistoryEnabled()) return
        commands.trySend(
            Command.RecordSafetyEvent(
                SafetyEventRecord(
                    id = idGenerator(),
                    recordedAtEpochMs = wallClock.nowEpochMs(),
                    kind = SafetyEventKind.BLOCKED_INTERVENTION,
                    profile = profile,
                    initiationSource = initiationSource,
                    reasonCode = reason.name,
                ),
            ),
        )
    }
}
