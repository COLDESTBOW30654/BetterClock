package de.jeanlucmakiola.clockula.domain.alarm

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.format.NextFireLabel
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.alarmAt
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * "Alarm set for … from now" speaks only for an alarm that will ring at a
 * natural occurrence, and rounds the way the row's countdown does (#19).
 */
class AlarmSetCountdownTest {

    private fun upcoming(
        nextFire: Instant?,
        source: FireSource = FireSource.OCCURRENCE,
        enabled: Boolean = true,
    ) = UpcomingAlarm(alarmAt(hour = 7, enabled = enabled), nextFire, source)

    @Test
    fun `an alarm due in hours and minutes says both`() {
        val countdown = AlarmSetCountdown.of(upcoming(T0 + 7.hours + 12.minutes), now = T0)

        assertThat(countdown).isEqualTo(NextFireLabel.InHoursMinutes(7, 12))
    }

    @Test
    fun `under a minute away is imminent`() {
        val countdown = AlarmSetCountdown.of(upcoming(T0 + 40.seconds), now = T0)

        assertThat(countdown).isEqualTo(NextFireLabel.Imminent)
    }

    @Test
    fun `minutes away rounds up, as the row does`() {
        val countdown = AlarmSetCountdown.of(upcoming(T0 + 4.minutes + 1.seconds), now = T0)

        assertThat(countdown).isEqualTo(NextFireLabel.InMinutes(5))
    }

    @Test
    fun `more than a day away says days and hours`() {
        val countdown = AlarmSetCountdown.of(upcoming(T0 + 2.days + 3.hours), now = T0)

        assertThat(countdown).isEqualTo(NextFireLabel.InDaysHours(2, 3))
    }

    @Test
    fun `a switched-off alarm says nothing`() {
        val countdown = AlarmSetCountdown.of(upcoming(nextFire = null, FireSource.NONE, enabled = false), now = T0)

        assertThat(countdown).isNull()
    }

    @Test
    fun `a snoozed alarm says nothing about its snooze`() {
        val countdown = AlarmSetCountdown.of(upcoming(T0 + 9.minutes, FireSource.SNOOZE), now = T0)

        assertThat(countdown).isNull()
    }

    @Test
    fun `a ringing alarm says nothing`() {
        val countdown = AlarmSetCountdown.of(upcoming(nextFire = null, FireSource.RESUMED_RING), now = T0)

        assertThat(countdown).isNull()
    }

    @Test
    fun `an unknown alarm says nothing`() {
        assertThat(AlarmSetCountdown.of(upcoming = null, now = T0)).isNull()
    }
}
