package de.jeanlucmakiola.clockula.domain.widget

import de.jeanlucmakiola.clockula.domain.alarm.UpcomingAlarm
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.time.Instant
import kotlin.time.toJavaInstant

/**
 * What the next-alarm widget shows. [hour]/[minute]/[dayOfWeek] are absolute —
 * never a relative "in 3h" — so the widget cannot go stale between the writes
 * that refresh it (`docs/PLAN.md` §9).
 */
data class NextAlarmWidgetModel(
    val hasAlarm: Boolean,
    val hour: Int = 0,
    val minute: Int = 0,
    val dayOfWeek: DayOfWeek? = null,
    val isToday: Boolean = false,
    val label: String = "",
    /**
     * The fire's date, when a weekday alone would be ambiguous: a week or more
     * away, as a scheduled date or the end of a pause can put it. Null within
     * the coming week, where "Thursday" can only mean one day.
     */
    val date: LocalDate? = null,
    /** [date] falls in another year than today, so it needs the year to be read right. */
    val dateNeedsYear: Boolean = false,
)

object NextAlarmWidgetPresenter {

    /** Today plus the six days after it: the span in which a weekday names one date. */
    private const val DAYS_A_WEEKDAY_NAMES = 7L

    /** The first [UpcomingAlarm] with a resolved fire time — `AlarmEngine.upcoming()`'s own sort already puts it first. */
    fun present(upcoming: List<UpcomingAlarm>, now: Instant, zone: ZoneId): NextAlarmWidgetModel {
        val next = upcoming.firstOrNull { it.nextFire != null } ?: return NextAlarmWidgetModel(hasAlarm = false)
        val fireAt = next.nextFire!!
        val zonedFire = ZonedDateTime.ofInstant(fireAt.toJavaInstant(), zone)
        val zonedNow = ZonedDateTime.ofInstant(now.toJavaInstant(), zone)
        return NextAlarmWidgetModel(
            hasAlarm = true,
            hour = zonedFire.hour,
            minute = zonedFire.minute,
            dayOfWeek = zonedFire.dayOfWeek,
            isToday = zonedFire.toLocalDate() == zonedNow.toLocalDate(),
            label = next.alarm.label,
            date = zonedFire.toLocalDate()
                .takeUnless { it.isBefore(zonedNow.toLocalDate().plusDays(DAYS_A_WEEKDAY_NAMES)) },
            dateNeedsYear = zonedFire.year != zonedNow.year,
        )
    }
}
