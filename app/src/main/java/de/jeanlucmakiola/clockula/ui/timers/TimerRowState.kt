package de.jeanlucmakiola.clockula.ui.timers

import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.timer.TimerInput
import de.jeanlucmakiola.clockula.domain.timer.TimerMode
import de.jeanlucmakiola.clockula.domain.timer.TimerReadings
import kotlin.time.Duration
import kotlin.time.Instant

data class TimerRowState(
    val id: Long,
    /** Verbatim; blank stays blank. */
    val label: String,
    val mode: TimerMode,
    /** What the row reads: the configured duration when IDLE, the snapshot otherwise. */
    val remaining: Duration,
    val duration: Duration,
    /** Elapsed fraction, clamped 0f..1f. It grows as the countdown falls. */
    val progress: Float,
)

sealed interface TimersUiState {
    /** Before the first repository emission. Not the empty state. */
    data object Loading : TimersUiState

    data class Loaded(
        val rows: List<TimerRowState>,
        val presets: List<Duration>,
        /** "Set timers with" (#31): the fields bring a FAB and an empty-state card. */
        val input: TimerInput = TimerInput.KEYPAD,
    ) : TimersUiState
}

internal object TimerListRows {
    /**
     * Pure. Storage order — `sortOrder`, then `id` — which is exactly the order
     * the repository already emits, so the screen re-asserts it rather than
     * inventing one of its own. An expired timer does **not** jump to the top:
     * a row that moves under a thumb is worse than a row the user has to look
     * for (D22). Never throws.
     */
    fun from(
        timers: List<Timer>,
        elapsedRealtime: Duration,
        wallClock: Instant,
    ): List<TimerRowState> = timers.sortedWith(compareBy({ it.sortOrder }, { it.id })).map { timer ->
        val reading = TimerReadings.of(timer, elapsedRealtime, wallClock)
        TimerRowState(
            id = timer.id,
            label = timer.label,
            mode = reading.mode,
            remaining = reading.remaining,
            duration = timer.duration,
            progress = progressOf(reading.remaining, timer.duration, reading.mode),
        )
    }

    /** A zero-length timer divides by nothing, and extra remaining time starts empty. */
    private fun progressOf(remaining: Duration, duration: Duration, mode: TimerMode): Float {
        if (mode == TimerMode.EXPIRED) return 1f
        if (duration <= Duration.ZERO) return 0f
        return (1f - (remaining / duration).toFloat()).coerceIn(0f, 1f)
    }
}
