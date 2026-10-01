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

    /**
     * The package that scheduled [systemNextAlarm], read from its show
     * intent's creator — M10's self-check uses this to tell "nobody's alarm",
     * "some other app's alarm" and "Clockula's own alarm" apart. Null when
     * there is no next alarm, or the platform cannot say who registered it.
     */
    fun systemNextAlarmOwnerPackage(): String?
}
