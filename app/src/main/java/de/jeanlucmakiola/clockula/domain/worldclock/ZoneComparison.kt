package de.jeanlucmakiola.clockula.domain.worldclock

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.time.Instant
import kotlin.time.toJavaInstant

data class ZoneComparison(
    /** The compared zone's local date-time at the instant asked about. */
    val localDateTime: LocalDateTime,
    /** Signed minutes the compared zone is ahead of home **at that instant**. */
    val offsetMinutes: Int,
    /** Signed whole days the compared zone's local date differs from home's. */
    val dayDifference: Int,
)

object ZoneComparisons {

    private const val SECONDS_PER_MINUTE = 60

    /**
     * Pure; wall clock. Both offsets are read at [at], so DST is the platform's
     * answer rather than arithmetic on a standard offset: Berlin↔Sydney is ten
     * hours apart in January and eight in July, and the two zones' summers do
     * not overlap.
     */
    fun compare(home: ZoneId, other: ZoneId, at: Instant): ZoneComparison {
        val instant = at.toJavaInstant()
        val homeLocal = instant.atZone(home)
        val otherLocal = instant.atZone(other)
        return ZoneComparison(
            localDateTime = otherLocal.toLocalDateTime(),
            offsetMinutes = offsetMinutes(otherLocal.offset.totalSeconds) -
                offsetMinutes(homeLocal.offset.totalSeconds),
            // The day comes from the two local dates, never from the offset:
            // Berlin and Honolulu are eleven hours apart and still on the same
            // calendar day at this instant.
            dayDifference = ChronoUnit.DAYS
                .between(homeLocal.toLocalDate(), otherLocal.toLocalDate())
                .toInt(),
        )
    }

    /** [zone]'s offset from UTC at [at], in signed minutes. */
    fun utcOffsetMinutes(zone: ZoneId, at: Instant): Int =
        offsetMinutes(zone.rules.getOffset(at.toJavaInstant()).totalSeconds)

    private fun offsetMinutes(totalSeconds: Int): Int = totalSeconds / SECONDS_PER_MINUTE
}

sealed interface OffsetLabel {
    data object Same : OffsetLabel

    /** [hours] and [minutes] are non-negative magnitudes; the variant carries the sign. */
    data class Ahead(val hours: Int, val minutes: Int) : OffsetLabel

    data class Behind(val hours: Int, val minutes: Int) : OffsetLabel
}

enum class DayLabel { YESTERDAY, TODAY, TOMORROW }

/**
 * Labels as **data**, not as strings — `NextFireFormat`'s precedent. The
 * wording lives in `strings.xml`, and the magnitude is split here so a
 * translator sees "4 hours 45 minutes ahead" rather than a signed 285 to
 * interpret.
 */
object ZoneOffsetFormat {

    private const val MINUTES_PER_HOUR = 60

    fun labelFor(offsetMinutes: Int): OffsetLabel {
        if (offsetMinutes == 0) return OffsetLabel.Same
        val magnitude = abs(offsetMinutes)
        val hours = magnitude / MINUTES_PER_HOUR
        val minutes = magnitude % MINUTES_PER_HOUR
        return if (offsetMinutes > 0) {
            OffsetLabel.Ahead(hours, minutes)
        } else {
            OffsetLabel.Behind(hours, minutes)
        }
    }

    /**
     * Clamped: anything at or below −1 is YESTERDAY, at or above +1 TOMORROW.
     * The extreme zones are 26 hours apart, so ±1 is the only outcome tzdata
     * can reach; the clamp makes the function total rather than hiding a case.
     */
    fun dayLabelFor(dayDifference: Int): DayLabel = when {
        dayDifference <= -1 -> DayLabel.YESTERDAY
        dayDifference >= 1 -> DayLabel.TOMORROW
        else -> DayLabel.TODAY
    }

    /** `"GMT"`, `"GMT+1"`, `"GMT+5:45"`, `"GMT-3:30"`. ASCII digits through `Locale.ROOT`. */
    fun gmtLabel(utcOffsetMinutes: Int): String {
        if (utcOffsetMinutes == 0) return "GMT"
        val sign = if (utcOffsetMinutes > 0) "+" else "-"
        val magnitude = abs(utcOffsetMinutes)
        val hours = magnitude / MINUTES_PER_HOUR
        val minutes = magnitude % MINUTES_PER_HOUR
        return if (minutes == 0) {
            String.format(Locale.ROOT, "GMT%s%d", sign, hours)
        } else {
            String.format(Locale.ROOT, "GMT%s%d:%02d", sign, hours, minutes)
        }
    }
}
