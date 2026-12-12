package de.jeanlucmakiola.clockula.domain.backup

import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.WeekStartPref
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeSettings
import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverSettings
import de.jeanlucmakiola.clockula.domain.timer.TimerInput
import de.jeanlucmakiola.clockula.domain.widget.QuickTimerWidgetSettings
import de.jeanlucmakiola.floret.prefs.ActionStyle
import de.jeanlucmakiola.floret.prefs.LayoutDensity
import de.jeanlucmakiola.floret.prefs.ThemeMode
import java.time.LocalDate
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Everything a backup carries — configuration only, never ring state or a
 * timer's running anchors (`docs/BACKUP.md`). The codec and the repository
 * both speak this shape; neither the JSON wire format nor the Room entities
 * leak into it.
 */
data class BackupContent(
    val exportedAt: Instant,
    val alarms: List<BackupAlarm>,
    val timers: List<BackupTimer>,
    val worldClocks: List<BackupWorldClock>,
    val settings: BackupSettings,
)

data class BackupAlarm(
    val time: TimeOfDay,
    val label: String,
    val enabled: Boolean,
    val repeatDays: RepeatDays,
    val skipNextOccurrence: Boolean,
    val ringtoneUri: String?,
    val vibrate: Boolean?,
    val snoozeMinutes: Int?,
    val snoozeLimit: Int?,
    val volumeRampSeconds: Int?,
    val dismissChallenge: DismissChallenge?,
    val deleteAfterUse: Boolean,
    val scheduledDate: LocalDate? = null,
    val pause: PauseRange? = null,
)

data class BackupTimer(
    val label: String,
    val duration: Duration,
    val ringtoneUri: String?,
    val sortOrder: Int,
    val deleteAfterUse: Boolean,
)

data class BackupWorldClock(
    val zoneId: String,
    val label: String?,
    val sortOrder: Int,
)

data class BackupSettings(
    val themeMode: ThemeMode,
    val dynamicColor: Boolean,
    val defaults: ClockDefaults,
    val timerPresets: List<Duration>,
    /** The world clock's "Display time with seconds" (#23). */
    val worldClockSeconds: Boolean,
    /** The world clock's "Compact home clock" (#29). */
    val compactHomeClock: Boolean = false,
    val screenSaver: ScreenSaverSettings,
    /** What the quick-timer Quick Settings tile starts (#26). */
    val quickTileDuration: Duration = QuickTimerWidgetSettings.DEFAULT,
    /** The first day of the week (#30). */
    val weekStart: WeekStartPref = WeekStartPref.Auto,
    /** Null for a file written before bedtime existed: restoring it keeps the current schedule. */
    val bedtime: BedtimeSettings? = null,
    /** The family's shared Density, Buttons and Reduce motion choices (floret core-prefs). */
    val density: LayoutDensity = LayoutDensity.COMFORTABLE,
    val actionStyle: ActionStyle = ActionStyle.ICONS,
    val reduceMotion: Boolean = false,
    /** How a timer's length is typed (#31). */
    val timerInput: TimerInput = TimerInput.KEYPAD,
)
