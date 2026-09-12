package de.jeanlucmakiola.clockula.domain.format

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

sealed interface NextFireLabel {
    data object NotScheduled : NextFireLabel
    data object Imminent : NextFireLabel
    data class InMinutes(val minutes: Int) : NextFireLabel
    data class InHoursMinutes(val hours: Int, val minutes: Int) : NextFireLabel
    data class InDaysHours(val days: Int, val hours: Int) : NextFireLabel
}

object NextFireFormat {
    /** Anything nearer than this reads as [NextFireLabel.Imminent]. */
    val IMMINENT_BELOW: Duration = 1.minutes

    private const val MINUTES_PER_HOUR = 60
    private const val HOURS_PER_DAY = 24
    private const val MINUTES_PER_DAY = HOURS_PER_DAY * MINUTES_PER_HOUR
    private const val MILLIS_PER_MINUTE = 60_000L

    fun labelFor(nextFire: Instant?, now: Instant): NextFireLabel =
        if (nextFire == null) NextFireLabel.NotScheduled else labelFor(nextFire - now)

    /** Whole minutes, rounded **up**. Zero and negative read as Imminent. */
    fun labelFor(remaining: Duration): NextFireLabel {
        if (remaining < IMMINENT_BELOW) return NextFireLabel.Imminent

        // Rounded up, the direction `ClockFormat.countdown` rounds: "in 9h 12m"
        // must mean *at least* nine hours and eleven-and-a-bit minutes.
        val wholeMinutes = ceilMinutes(remaining)
        return when {
            wholeMinutes < MINUTES_PER_HOUR -> NextFireLabel.InMinutes(wholeMinutes)
            wholeMinutes < MINUTES_PER_DAY -> NextFireLabel.InHoursMinutes(
                hours = wholeMinutes / MINUTES_PER_HOUR,
                minutes = wholeMinutes % MINUTES_PER_HOUR,
            )
            // Past a day the unit is an hour, so the rounding moves up with it:
            // 6d 23h 59m reads "in 7d", not "in 6d 23h".
            else -> ceilHours(remaining).let { hours ->
                NextFireLabel.InDaysHours(days = hours / HOURS_PER_DAY, hours = hours % HOURS_PER_DAY)
            }
        }
    }

    private fun ceilMinutes(remaining: Duration): Int = ceilUnits(remaining, MILLIS_PER_MINUTE)

    private fun ceilHours(remaining: Duration): Int = ceilUnits(remaining, MILLIS_PER_MINUTE * MINUTES_PER_HOUR)

    private fun ceilUnits(remaining: Duration, unitMillis: Long): Int {
        val millis = remaining.inWholeMilliseconds
        return ((millis + unitMillis - 1) / unitMillis).toInt()
    }
}
