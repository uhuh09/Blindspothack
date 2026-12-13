package com.example.grounding.app.replay

import com.example.grounding.app.R
import com.example.grounding.engine.calibration.FeatureWindow
import com.example.grounding.engine.calibration.ReplayFilter
import com.example.grounding.engine.calibration.SyntheticChangeDetector.Companion.BASELINE_WINDOWS
import com.example.grounding.engine.calibration.SyntheticChangeDetector.Companion.SUSTAINED_MS
import com.example.grounding.engine.calibration.SyntheticChangeDetector.Companion.WINDOW_MS
import kotlinx.coroutines.delay

/** Presentation fixtures only. No live inputs, event labels or canned decisions reach the detector. */
internal enum class Example(val title: Int) {
    CHANGE(R.string.replay_shift),
    ROUTINE(R.string.replay_routine),
    WALK(R.string.replay_exercise),
    MISSING(R.string.replay_missing),
    MATCH(R.string.replay_match),
}

internal data class Frame(
    val example: Example,
    val sample: FeatureWindow,
    val step: Int,
    val result: ReplayFilter.Decision? = null,
) {
    val elapsed get() = step * WINDOW_MS / 1000
    val total get() = SUSTAINED_MS / 1000
}

// Speed up only the presentation clock. The detector always sees full, consecutive 30-second windows.
private const val FRAME_DELAY_MS = 550L
private const val HISTORY_STEPS = 4

internal suspend fun replay(
    example: Example,
    render: (Frame) -> Unit,
) {
    val filter = ReplayFilter()
    val ordinary = FeatureWindow(0, 0.42, 12.0, 73.0, 1f, 1f, 1f)
    var end = 0L

    fun feed(w: FeatureWindow): ReplayFilter.Decision {
        end += WINDOW_MS
        return filter.accept(w.copy(timestampMs = end))
    }

    repeat(BASELINE_WINDOWS) { feed(ordinary.copy(wearableBpm = 72.0 + it % 3)) }
    render(Frame(example, ordinary, -1))
    delay(FRAME_DELAY_MS)
    val previous = if (example == Example.WALK) ordinary.copy(motionRms = 1.38, wearableBpm = 101.0) else ordinary
    repeat(HISTORY_STEPS) { feed(previous) }
    render(Frame(example, previous, 0))
    val steps = (SUSTAINED_MS / WINDOW_MS).toInt()
    for (step in 1..steps) {
        delay(FRAME_DELAY_MS)
        val changed =
            ordinary.copy(
                motionRms = 0.09 - step * 0.01,
                screenActiveSeconds = 28.0,
                wearableBpm = 90.0 + step,
            )
        val sample =
            when (example) {
                Example.ROUTINE -> ordinary
                Example.MISSING -> changed.copy(wearableBpm = null, wearableQuality = 0f)
                Example.CHANGE, Example.WALK, Example.MATCH -> changed
            }
        val result = feed(sample)
        val terminal = result == ReplayFilter.Decision.CANDIDATE || step == steps
        render(Frame(example, sample, step, result.takeIf { terminal }))
        if (terminal) break
    }
}
