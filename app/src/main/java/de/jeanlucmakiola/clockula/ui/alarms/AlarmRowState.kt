package de.jeanlucmakiola.clockula.ui.alarms

import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.alarm.AlarmSchedule
import de.jeanlucmakiola.clockula.domain.alarm.FireSource
import de.jeanlucmakiola.clockula.domain.alarm.UpcomingAlarm
import de.jeanlucmakiola.clockula.domain.alarm.UpcomingNotices
import de.jeanlucmakiola.clockula.domain.format.NextFireFormat
import de.jeanlucmakiola.clockula.domain.format.NextFireLabel
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Instant

data class AlarmRowState(
    val id: Long,
    val time: TimeOfDay,
    /** Verbatim; blank stays blank — the row supplies the fallback. */
    val label: String,
    val enabled: Boolean,
    /** Carried raw: the summary needs the locale, which belongs to the composable. */
    val repeatDays: RepeatDays,
    val nextFire: NextFireLabel,
    val snoozed: Boolean,
    val ringing: Boolean,
    val skippingNext: Boolean,
    /** A one-shot's date while it is still ahead; null once it has gone by. */
    val scheduledDate: LocalDate? = null,
    /** A repeating alarm's pause while any day of it is still to come. */
    val pause: PauseRange? = null,
    /** [pause] covers today already, so only its end is news. */
    val pauseBegun: Boolean = false,
    /** The earliest non-null next fire. Never a ringing alarm. */
    val isNext: Boolean,
    /**
     * The occurrence the row's Dismiss chip would dismiss, while the alarm is
     * inside the same window as the upcoming notification; null outside it (#16).
     */
    val dismissibleFireAt: Instant? = null,
)

sealed interface AlarmsUiState {
    /** Before the first repository emission. Not the empty state. */
    data object Loading : AlarmsUiState
    data class Loaded(val rows: List<AlarmRowState>) : AlarmsUiState
}

internal object AlarmListRows {
    /** Pure. Orders by time of day then id; marks `isNext`; never throws. */
    fun from(upcoming: List<UpcomingAlarm>, now: Instant, zone: ZoneId): List<AlarmRowState> {
        // The mark goes on the earliest *coming* alarm — the engine's own order,
        // which is not the list's (M5 D13): a row must not move because a
        // countdown crossed another row's.
        val next = upcoming
            .filter { it.nextFire != null && it.source != FireSource.RESUMED_RING }
            .minWithOrNull(compareBy({ it.nextFire }, { it.alarm.id }))

        return upcoming
            .sortedWith(compareBy({ it.alarm.time.minutesOfDay }, { it.alarm.id }))
            .map { entry ->
                val alarm = entry.alarm
                val ringing = entry.source == FireSource.RESUMED_RING
                val pause = AlarmSchedule.currentPause(alarm, now, zone)
                AlarmRowState(
                    id = alarm.id,
                    time = alarm.time,
                    label = alarm.label,
                    enabled = alarm.enabled,
                    repeatDays = alarm.repeatDays,
                    nextFire = NextFireFormat.labelFor(entry.nextFire, now),
                    snoozed = entry.source == FireSource.SNOOZE,
                    ringing = ringing,
                    // A one-shot alarm answers a skip by disabling itself, so
                    // only a repeating alarm can be "skipping next" (M5 D14).
                    skippingNext = alarm.skipNextOccurrence && alarm.repeatDays.isRepeating,
                    scheduledDate = AlarmSchedule.upcomingDate(alarm, now, zone),
                    pause = pause,
                    pauseBegun = pause != null && !pause.start.isAfter(AlarmSchedule.today(now, zone)),
                    isNext = !ringing && next?.alarm?.id == alarm.id,
                    dismissibleFireAt = entry.nextFire
                        ?.takeIf { UpcomingNotices.isInWindow(it, entry.source, now) },
                )
            }
    }
}
