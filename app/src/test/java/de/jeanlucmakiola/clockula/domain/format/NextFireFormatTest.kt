package de.jeanlucmakiola.clockula.domain.format

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.testing.T0
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * "in 9h 12m" must mean *at least* nine hours and eleven-and-a-bit minutes, so
 * whole minutes round **up** — the direction `ClockFormat.countdown` already
 * rounds (M5 D10). The wording is the composable's; the decision is here.
 */
class NextFireFormatTest {

    private fun labelIn(remaining: Duration): NextFireLabel =
        NextFireFormat.labelFor(nextFire = T0 + remaining, now = T0)

    @Test
    fun `no next fire is not scheduled`() {
        val label = NextFireFormat.labelFor(nextFire = null, now = T0)

        assertThat(label).isEqualTo(NextFireLabel.NotScheduled)
    }

    @Test
    fun `a fire at this very moment is imminent`() {
        val label = labelIn(Duration.ZERO)

        assertThat(label).isEqualTo(NextFireLabel.Imminent)
    }

    @Test
    fun `thirty seconds out is imminent`() {
        val label = labelIn(30.seconds)

        assertThat(label).isEqualTo(NextFireLabel.Imminent)
    }

    @Test
    fun `fifty-nine seconds out is imminent`() {
        val label = labelIn(59.seconds)

        assertThat(label).isEqualTo(NextFireLabel.Imminent)
    }

    @Test
    fun `a fire inside the grace window is imminent, never negative`() {
        val label = NextFireFormat.labelFor(nextFire = T0 - 1.seconds, now = T0)

        assertThat(label).isEqualTo(NextFireLabel.Imminent)
    }

    @Test
    fun `exactly one minute out reads as one minute`() {
        val label = labelIn(60.seconds)

        assertThat(label).isEqualTo(NextFireLabel.InMinutes(1))
    }

    @Test
    fun `sixty-one seconds rounds up to two minutes`() {
        val label = labelIn(61.seconds)

        assertThat(label).isEqualTo(NextFireLabel.InMinutes(2))
    }

    @Test
    fun `fifty-nine whole minutes stays in minutes`() {
        val label = labelIn(59.minutes)

        assertThat(label).isEqualTo(NextFireLabel.InMinutes(59))
    }

    @Test
    fun `the rounding up crosses the hour boundary`() {
        val label = labelIn(59.minutes + 1.seconds)

        assertThat(label).isEqualTo(NextFireLabel.InHoursMinutes(1, 0))
    }

    @Test
    fun `exactly one hour reads as one hour and no minutes`() {
        val label = labelIn(60.minutes)

        assertThat(label).isEqualTo(NextFireLabel.InHoursMinutes(1, 0))
    }

    @Test
    fun `nine hours and twelve minutes reads as itself`() {
        val label = labelIn(9.hours + 12.minutes)

        assertThat(label).isEqualTo(NextFireLabel.InHoursMinutes(9, 12))
    }

    @Test
    fun `a half minute inside the hour rounds up to the next minute`() {
        val label = labelIn(9.hours + 11.minutes + 30.seconds)

        assertThat(label).isEqualTo(NextFireLabel.InHoursMinutes(9, 12))
    }

    @Test
    fun `the last minute of the day stays in hours and minutes`() {
        val label = labelIn(23.hours + 59.minutes)

        assertThat(label).isEqualTo(NextFireLabel.InHoursMinutes(23, 59))
    }

    @Test
    fun `the rounding up crosses the day boundary`() {
        val label = labelIn(23.hours + 59.minutes + 30.seconds)

        assertThat(label).isEqualTo(NextFireLabel.InDaysHours(1, 0))
    }

    @Test
    fun `exactly one day reads as one day and no hours`() {
        val label = labelIn(24.hours)

        assertThat(label).isEqualTo(NextFireLabel.InDaysHours(1, 0))
    }

    @Test
    fun `a weekly alarm's range reads in days and hours`() {
        val label = labelIn(6.days + 23.hours)

        assertThat(label).isEqualTo(NextFireLabel.InDaysHours(6, 23))
    }

    @Test
    fun `the rounding up crosses the week boundary`() {
        val label = labelIn(6.days + 23.hours + 59.minutes)

        assertThat(label).isEqualTo(NextFireLabel.InDaysHours(7, 0))
    }
}
