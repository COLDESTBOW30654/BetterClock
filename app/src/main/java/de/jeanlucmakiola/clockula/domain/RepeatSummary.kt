package de.jeanlucmakiola.clockula.domain

import java.time.DayOfWeek

sealed interface RepeatSummary {
    data object Once : RepeatSummary
    data object EveryDay : RepeatSummary
    data object Weekdays : RepeatSummary
    data object Weekends : RepeatSummary

    /** The mask's days, ordered from the locale's first day of week. Never empty. */
    data class SomeDays(val days: List<DayOfWeek>) : RepeatSummary
}

object RepeatDaysSummary {
    fun of(repeatDays: RepeatDays, firstDayOfWeek: DayOfWeek): RepeatSummary = when (repeatDays.mask) {
        RepeatDays.NONE.mask -> RepeatSummary.Once
        RepeatDays.EVERY_DAY.mask -> RepeatSummary.EveryDay
        RepeatDays.WEEKDAYS.mask -> RepeatSummary.Weekdays
        RepeatDays.WEEKENDS.mask -> RepeatSummary.Weekends
        // Anything else is the days themselves, in the reader's own week order —
        // "Mon, Wed, Fri" says more than any invented shorthand would.
        else -> RepeatSummary.SomeDays(
            RepeatDaysOrder.startingAt(firstDayOfWeek).filter { it in repeatDays },
        )
    }
}

object RepeatDaysOrder {
    /** All seven days, starting at [firstDayOfWeek]. */
    fun startingAt(firstDayOfWeek: DayOfWeek): List<DayOfWeek> =
        List(DayOfWeek.entries.size) { firstDayOfWeek.plus(it.toLong()) }
}
