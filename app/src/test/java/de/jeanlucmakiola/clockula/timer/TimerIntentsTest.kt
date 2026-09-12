package de.jeanlucmakiola.clockula.timer

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import org.junit.jupiter.api.Test

/**
 * §5.17 — 5 cases. Two `PendingIntent`s sharing a request code silently
 * overwrite each other, and M6 adds a second family of them — so the assertion
 * that matters is over the **union** of both objects' codes (D16).
 */
class TimerIntentsTest {

    private val actions: List<String> get() = listOf(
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

    /** §5.17 #1 */
    @Test
    fun `no two timer request codes collide`() {
        assertThat(TimerIntents.ALL_REQUEST_CODES).containsNoDuplicates()
    }

    /** §5.17 #2 */
    @Test
    fun `no timer request code collides with an alarm's`() {
        val union = TimerIntents.ALL_REQUEST_CODES + AlarmIntents.ALL_REQUEST_CODES

        assertThat(union).containsNoDuplicates()
    }

    /** §5.17 #3 */
    @Test
    fun `the per-timer stride separates both ids and bases`() {
        val sameBase = listOf(
            TimerIntents.requestCodeFor(TimerIntents.REQUEST_PAUSE, 1L),
            TimerIntents.requestCodeFor(TimerIntents.REQUEST_PAUSE, 2L),
        )
        val sameId = listOf(
            TimerIntents.requestCodeFor(TimerIntents.REQUEST_PAUSE, 1L),
            TimerIntents.requestCodeFor(TimerIntents.REQUEST_RESET, 1L),
        )

        // `requestCodeFor(REQUEST_PAUSE, 1L)` is deliberately in both lists: the
        // function is deterministic (a `PendingIntent`'s cancel has to recompute
        // the code its schedule used), so the union has that one code twice by
        // construction. What the stride has to guarantee is that varying either
        // input alone moves the code — three distinct codes across four calls.
        assertThat(sameBase).containsNoDuplicates()
        assertThat(sameId).containsNoDuplicates()
        assertThat((sameBase + sameId).distinct()).hasSize(3)
    }

    /** §5.17 #4 */
    @Test
    fun `a per-timer code can never be a raw slot code`() {
        val raw = TimerIntents.ALL_REQUEST_CODES + AlarmIntents.ALL_REQUEST_CODES
        val derived = TimerIntents.ALL_REQUEST_CODES.flatMap { base ->
            listOf(0L, 1L, 7L, 99_999L, 100_000L).map { TimerIntents.requestCodeFor(base, it) }
        }

        assertThat(derived.filter { it in raw }).isEmpty()
    }

    /** §5.17 #5 */
    @Test
    fun `every action is namespaced to this application and distinct from the alarm's`() {
        assertThat(actions.filterNot { it.startsWith("de.jeanlucmakiola.clockula.") }).isEmpty()
        assertThat(actions + alarmActions).containsNoDuplicates()
    }
}
