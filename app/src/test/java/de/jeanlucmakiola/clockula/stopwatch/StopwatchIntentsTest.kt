package de.jeanlucmakiola.clockula.stopwatch

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import de.jeanlucmakiola.clockula.timer.TimerIntents
import org.junit.jupiter.api.Test

/**
 * §5.12 — 4 cases. A third family of `PendingIntent`s, and two of them sharing
 * a request code silently overwrite each other — so the assertion that matters
 * is over the **union** of all three objects' codes (D16).
 */
class StopwatchIntentsTest {

    private val stopwatchActions: List<String> get() = listOf(
        StopwatchIntents.ACTION_LAP,
        StopwatchIntents.ACTION_PAUSE,
        StopwatchIntents.ACTION_RESUME,
        StopwatchIntents.ACTION_RESET,
        StopwatchIntents.ACTION_SHOW_STOPWATCH,
        StopwatchIntents.ACTION_SERVICE_STOP,
    )

    private val timerActions: List<String> get() = listOf(
        TimerIntents.ACTION_EXPIRY,
        TimerIntents.ACTION_PAUSE,
        TimerIntents.ACTION_RESUME,
        TimerIntents.ACTION_RESET,
        TimerIntents.ACTION_ADD_TIME,
        TimerIntents.ACTION_SHOW_TIMERS,
        TimerIntents.ACTION_SERVICE_STOP,
    )

    private val alarmActions: List<String> get() = listOf(
        AlarmIntents.ACTION_FIRE,
        AlarmIntents.ACTION_AUTO_SILENCE,
        AlarmIntents.ACTION_SNOOZE,
        AlarmIntents.ACTION_DISMISS,
    )

    /** §5.12 #1 */
    @Test
    fun `no two stopwatch request codes collide`() {
        assertThat(StopwatchIntents.ALL_REQUEST_CODES).containsNoDuplicates()
    }

    /** §5.12 #2 */
    @Test
    fun `no stopwatch request code collides with an alarm's or a timer's`() {
        val union = AlarmIntents.ALL_REQUEST_CODES +
            TimerIntents.ALL_REQUEST_CODES +
            StopwatchIntents.ALL_REQUEST_CODES

        assertThat(union).containsNoDuplicates()
    }

    /** §5.12 #3 */
    @Test
    fun `a per-timer code can never be a stopwatch code`() {
        val derived = TimerIntents.ALL_REQUEST_CODES.flatMap { base ->
            listOf(0L, 1L, 7L, 99_999L, 100_000L).map { TimerIntents.requestCodeFor(base, it) }
        }

        assertThat(derived.filter { it in StopwatchIntents.ALL_REQUEST_CODES }).isEmpty()
    }

    /** §5.12 #4 */
    @Test
    fun `every stopwatch action is namespaced and distinct from the other two families`() {
        assertThat(stopwatchActions.filterNot { it.startsWith("de.jeanlucmakiola.clockula.") }).isEmpty()
        assertThat(stopwatchActions + timerActions + alarmActions).containsNoDuplicates()
    }
}
