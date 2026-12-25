package de.jeanlucmakiola.clockula.domain.alarm

import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.AlarmSettings
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAlarmEffect
import java.time.LocalDate
import kotlin.time.Duration
import kotlin.time.Instant

data class UpcomingAlarm(
    val alarm: Alarm,
    val nextFire: Instant?,
    val source: FireSource,
    val shiftMinutes: Int = 0,
    val mutedByGlobalRule: Boolean = false,
    val matchedGlobalRules: List<String> = emptyList(),
    val globalEffect: GlobalAlarmEffect = GlobalAlarmEffect.NONE,
    val occurrenceDate: LocalDate? = null,
)

data class ScheduledFire(
    val alarmId: Long,
    val fireAt: Instant,
    val source: FireSource,
    val mode: ScheduleMode,
)

/** Everything the ringing service needs, rebuilt from persisted state after a kill. */
data class RingSession(
    val alarm: Alarm,
    val settings: AlarmSettings,
    val startedAt: Instant,
    val canSnooze: Boolean,
    /** The app-wide volume-button setting, read with the rest of the session. */
    val volumeButtons: VolumeButtonAction = VolumeButtonAction.CONTROL_VOLUME,
    /** 全局规则覆盖后的自动静音时长（可选）。 */
    val silenceAfterOverride: Duration? = null,
)

sealed interface FireOutcome {
    data class Ringing(val alarmId: Long) : FireOutcome
    data object Ignored : FireOutcome
}

/** What [de.jeanlucmakiola.clockula.alarm.AlarmEngine.dismissUpcoming] did (M9 D14). */
sealed interface DismissOutcome {
    /** It was ringing; the cycle closed. */
    data class Dismissed(val alarmId: Long) : DismissOutcome

    /** Repeating: the upcoming instance is skipped, the alarm stays enabled. */
    data class SkippedNext(val alarmId: Long) : DismissOutcome

    /** One-shot: disabled — or deleted, when it was transient. */
    data class Disabled(val alarmId: Long) : DismissOutcome

    /** Unknown id, or an alarm with no upcoming instance. Nothing was written. */
    data object NotFound : DismissOutcome

    /**
     * The occurrence a notice or row named is no longer the one to come: it
     * started ringing, or the alarm moved. Nothing was dismissed (#16).
     */
    data object Stale : DismissOutcome
}

sealed interface SnoozeOutcome {
    data class Snoozed(val alarmId: Long, val until: Instant, val remainingSnoozes: Int) : SnoozeOutcome

    /** The limit was already reached; the alarm was dismissed instead. */
    data class LimitReached(val alarmId: Long) : SnoozeOutcome

    /** The limit was already reached and the caller asked for the alarm to keep ringing. */
    data class Refused(val alarmId: Long) : SnoozeOutcome

    data object NotRinging : SnoozeOutcome
}
