package de.jeanlucmakiola.clockula.domain.timer

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.expiredTimer
import de.jeanlucmakiola.clockula.testing.pausedTimer
import de.jeanlucmakiola.clockula.testing.runningTimerWith
import de.jeanlucmakiola.clockula.testing.timerAt
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * §5.5 — 12 cases. One notification for however many timers: the subject, and
 * a count (D17). Its countdown is the platform chronometer, so the base is a
 * wall-clock instant and the service posts once per state change rather than
 * once per second (D19). `alertOnce` is false exactly once per ring session.
 */
class TimerNotificationPolicyTest {

    private val now: Duration = 1_000.seconds
    private val wall: Instant = T0

    private fun reading(timer: Timer, mode: TimerMode, remaining: Duration) =
        TimerReading(timer, mode, remaining)

    private fun running(id: Long = 7L, left: Duration = 90.seconds, label: String = "Pasta") =
        reading(
            runningTimerWith(id = id, left = left, elapsedNow = now, wallNow = wall, label = label),
            TimerMode.RUNNING,
            left,
        )

    private fun paused(id: Long = 7L, remaining: Duration = 4.minutes + 32.seconds) =
        reading(pausedTimer(id = id, remaining = remaining), TimerMode.PAUSED, remaining)

    private fun expired(id: Long = 7L) =
        reading(expiredTimer(id = id), TimerMode.EXPIRED, Duration.ZERO)

    /** §5.5 #1 */
    @Test
    fun `nothing active is no notification`() {
        assertThat(TimerNotificationPolicy.stateFor(emptyList(), alreadyAlerted = false)).isNull()
    }

    /** §5.5 #2 */
    @Test
    fun `a running subject offers stop, pause and plus one minute, and a chronometer base`() {
        val subject = running()

        val state = TimerNotificationPolicy.stateFor(listOf(subject), alreadyAlerted = false)!!

        assertThat(state.actions to state.chronometerBase).isEqualTo(
            listOf(
                TimerNotificationAction.RESET,
                TimerNotificationAction.PAUSE,
                TimerNotificationAction.ADD_MINUTE,
            ) to
                subject.timer.endsAtWallClock,
        )
        assertThat(state.duration).isEqualTo(subject.timer.duration)
    }

    /** §5.5 #3 */
    @Test
    fun `a paused subject offers stop, resume and plus one minute, and reads its banked remainder`() {
        val state = TimerNotificationPolicy.stateFor(listOf(paused()), alreadyAlerted = false)!!

        assertThat(listOf(state.actions, state.chronometerBase, state.remaining)).containsExactly(
            listOf(
                TimerNotificationAction.RESET,
                TimerNotificationAction.RESUME,
                TimerNotificationAction.ADD_MINUTE,
            ),
            null,
            4.minutes + 32.seconds,
        ).inOrder()
    }

    /** §5.5 #4 */
    @Test
    fun `an expired subject offers stop and plus one minute at zero`() {
        val state = TimerNotificationPolicy.stateFor(listOf(expired()), alreadyAlerted = false)!!

        assertThat(listOf(state.actions, state.chronometerBase, state.remaining)).containsExactly(
            listOf(TimerNotificationAction.RESET, TimerNotificationAction.ADD_MINUTE),
            null,
            Duration.ZERO,
        ).inOrder()
    }

    /** §5.5 #5 */
    @Test
    fun `the expired timer is the subject over the running one`() {
        val state = TimerNotificationPolicy.stateFor(
            listOf(expired(id = 3L), running(id = 7L)),
            alreadyAlerted = false,
        )!!

        assertThat(state.subjectId to state.mode).isEqualTo(3L to TimerMode.EXPIRED)
    }

    /** §5.5 #6 */
    @Test
    fun `the others are counted, not listed`() {
        val state = TimerNotificationPolicy.stateFor(
            listOf(expired(id = 1L), running(id = 2L), running(id = 3L), paused(id = 4L)),
            alreadyAlerted = false,
        )!!

        assertThat(state.otherActiveTimers).isEqualTo(3)
    }

    /** §5.5 #7 */
    @Test
    fun `one active timer counts no others and never a negative`() {
        val state = TimerNotificationPolicy.stateFor(listOf(running()), alreadyAlerted = false)!!

        assertThat(state.otherActiveTimers).isEqualTo(0)
    }

    /** §5.5 #8 */
    @Test
    fun `an idle timer is not one of the others`() {
        // `active` has already dropped the idle rows (D7), so the count is over
        // what is left — two active timers are one subject and one other.
        val state = TimerNotificationPolicy.stateFor(
            listOf(running(id = 1L), paused(id = 2L)),
            alreadyAlerted = false,
        )!!

        assertThat(state.otherActiveTimers).isEqualTo(1)
    }

    /** §5.5 #9 */
    @Test
    fun `an expiry heads-up once per session`() {
        val state = TimerNotificationPolicy.stateFor(listOf(expired()), alreadyAlerted = false)!!

        assertThat(state.alertOnce).isFalse()
    }

    /** §5.5 #10 */
    @Test
    fun `the second post of the same session does not heads-up again`() {
        val state = TimerNotificationPolicy.stateFor(listOf(expired()), alreadyAlerted = true)!!

        assertThat(state.alertOnce).isTrue()
    }

    @Test
    fun `an expiry held back by a ringing alarm does not heads-up yet`() {
        val state = TimerNotificationPolicy.stateFor(
            listOf(expired()),
            alreadyAlerted = false,
            ringSuppressed = true,
        )!!

        assertThat(state.alertOnce).isTrue()
    }

    /** §5.5 #11 */
    @Test
    fun `a countdown never alerts`() {
        val states = listOf(running(), paused())
            .map { TimerNotificationPolicy.stateFor(listOf(it), alreadyAlerted = false)!! }

        assertThat(states.map { it.alertOnce }).containsExactly(true, true)
    }

    /** §5.5 #12 */
    @Test
    fun `a running row with no wall-clock end falls back to a static readout`() {
        val corrupt = timerAt(
            id = 7L,
            state = TimerState.RUNNING,
            remaining = 90.seconds,
            startedAtElapsedRealtime = now,
            endsAtElapsedRealtime = now + 90.seconds,
            endsAtWallClock = null,
        )

        val state = TimerNotificationPolicy.stateFor(
            listOf(reading(corrupt, TimerMode.RUNNING, 90.seconds)),
            alreadyAlerted = false,
        )!!

        assertThat(state.chronometerBase to state.remaining).isEqualTo(null to 90.seconds)
    }
}
