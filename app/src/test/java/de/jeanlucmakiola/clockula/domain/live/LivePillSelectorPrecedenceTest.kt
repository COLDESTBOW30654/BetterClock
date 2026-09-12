package de.jeanlucmakiola.clockula.domain.live

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.timer.TimerReadings
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.expiredTimer
import de.jeanlucmakiola.clockula.testing.pausedTimer
import de.jeanlucmakiola.clockula.testing.runningTimerWith
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * §5.2 — 1 case. M6 extracts the pill's precedence into [TimerReadings] so the
 * pill, the notification and the ring share one ordering rather than three
 * copies (D7). This is the cross-check that the two callers agree;
 * `LivePillSelectorTest` passing **unmodified** is the other half of the proof,
 * which is why this case lives in its own file rather than inside it.
 */
class LivePillSelectorPrecedenceTest {

    private val now: Duration = 1_000.seconds
    private val wall: Instant = T0

    /** §5.2 #1 */
    @Test
    fun `the pill's subject is the one the shared precedence names`() {
        val timers = listOf(
            runningTimerWith(id = 1L, left = 90.seconds, elapsedNow = now, wallNow = wall, sortOrder = 0),
            expiredTimer(id = 2L, sortOrder = 1),
            runningTimerWith(id = 3L, left = 30.seconds, elapsedNow = now, wallNow = wall, sortOrder = 2),
            pausedTimer(id = 4L, remaining = 1.minutes, sortOrder = 3),
        )

        val pill = LivePillSelector.select(timers, StopwatchRun(), now, wall)
        val shared = TimerReadings.subject(TimerReadings.active(timers, now, wall))

        assertThat((pill?.subject as LivePillSubject.TimerSubject).timerId)
            .isEqualTo(shared?.timer?.id)
    }
}
