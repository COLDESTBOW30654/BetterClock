package de.jeanlucmakiola.clockula.domain

import java.time.DayOfWeek
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * Which day the week starts on wherever Clockula lays one out: the repeat-day
 * buttons and the alarm list's day summaries (#30). [Auto] follows the locale,
 * which on Android 14 and up carries the regional first-day preference too;
 * [Day] pins any of the seven. After Calendula's own.
 */
sealed interface WeekStartPref {
    data object Auto : WeekStartPref
    data class Day(val day: DayOfWeek) : WeekStartPref

    /** What the preference and the backup store: [AUTO], or a [DayOfWeek] name. */
    val storageValue: String
        get() = when (this) {
            Auto -> AUTO
            is Day -> day.name
        }

    companion object {
        const val AUTO = "AUTO"

        /** [Auto], then Monday to Sunday: the picker's options. */
        val OPTIONS: List<WeekStartPref> = listOf(Auto) + DayOfWeek.entries.map(::Day)

        /** Absent, [AUTO] or anything unrecognised reads as [Auto]. */
        fun parse(stored: String?): WeekStartPref =
            DayOfWeek.entries.firstOrNull { it.name == stored }?.let(::Day) ?: Auto
    }
}

/** The concrete first day: the pinned one, or [locale]'s (Monday in DE, Sunday in en-US). */
fun WeekStartPref.resolveFirstDay(locale: Locale): DayOfWeek = when (this) {
    is WeekStartPref.Day -> day
    WeekStartPref.Auto -> WeekFields.of(locale).firstDayOfWeek
}
