package de.jeanlucmakiola.clockula.alarm

import de.jeanlucmakiola.clockula.domain.alarm.ScheduleMode
import kotlin.time.Instant

/** The AlarmManager seam. Two slots, deliberately separate. */
interface AlarmScheduler {
    /** Replaces the single next-alarm registration. Returns the mode actually used. */
    fun scheduleNext(fireAt: Instant, alarmId: Long): ScheduleMode

    fun cancelNext()

    fun scheduleAutoSilence(at: Instant, alarmId: Long)

    fun cancelAutoSilence()

    /** `AlarmManager.getNextAlarmClock()`, as the *system* sees it. */
    fun systemNextAlarm(): Instant?
}
