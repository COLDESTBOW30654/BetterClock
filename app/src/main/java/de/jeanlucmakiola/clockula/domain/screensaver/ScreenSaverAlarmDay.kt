package de.jeanlucmakiola.clockula.domain.screensaver

import java.time.LocalDate

/**
 * How the screen saver names the day of the next alarm. A weekday alone
 * ("Thu") is only unambiguous for the coming six days: a weekly alarm whose
 * time has passed today next rings in seven, and a skipped one in fourteen,
 * and either would read as today's. Those carry their date as well.
 */
object ScreenSaverAlarmDay {

    private const val DAYS_A_WEEKDAY_NAMES = 7L

    fun weekdayIsEnough(fireDate: LocalDate, today: LocalDate): Boolean =
        fireDate.isBefore(today.plusDays(DAYS_A_WEEKDAY_NAMES))
}
