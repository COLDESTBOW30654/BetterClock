package de.jeanlucmakiola.clockula.data.prefs

import de.jeanlucmakiola.clockula.domain.ClockLimits
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.WeekStartPref
import de.jeanlucmakiola.clockula.domain.Zones
import de.jeanlucmakiola.clockula.domain.alarm.VolumeButtonAction
import de.jeanlucmakiola.clockula.domain.holiday.HolidayDefaults
import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.domain.timer.TimerInput
import de.jeanlucmakiola.floret.prefs.Pref
import de.jeanlucmakiola.floret.prefs.booleanPref
import de.jeanlucmakiola.floret.prefs.enumPref
import de.jeanlucmakiola.floret.prefs.intPref
import de.jeanlucmakiola.floret.prefs.longPref
import de.jeanlucmakiola.floret.prefs.nullableStringPref
import de.jeanlucmakiola.floret.prefs.stringPref

/**
 * The clock defaults' on-disk keys. Reads and writes both clamp through
 * [Pref.map], so a value the user could never choose — a hand-edited file, a
 * restored backup from a future version — cannot come back out of the store.
 */
object ClockPrefs {

    val snoozeMinutes: Pref<Int> = intPref("default_snooze_minutes", 10).clampedTo(ClockLimits.SNOOZE_MINUTES)

    val snoozeLimit: Pref<Int> = intPref("default_snooze_limit", 3).clampedTo(ClockLimits.SNOOZE_LIMIT)

    val vibrate: Pref<Boolean> = booleanPref("default_vibrate", true)

    val volumeRampSeconds: Pref<Int> = intPref("default_volume_ramp_seconds", 15).clampedTo(ClockLimits.VOLUME_RAMP_SECONDS)

    val alarmRingtoneUri: Pref<String?> = nullableStringPref("default_alarm_ringtone_uri").blankAsAbsent()

    val timerRingtoneUri: Pref<String?> = nullableStringPref("default_timer_ringtone_uri").blankAsAbsent()

    /**
     * The timers' own vibration (#22). Until it existed a timer vibrated
     * exactly when [vibrate] said so; `SettingsPrefs.settleTimerVibrate` copies
     * that over once, so nobody's timers change on update. The default is
     * [vibrate]'s, for the moment before that lands.
     */
    val timerVibrate: Pref<Boolean> = booleanPref("default_timer_vibrate", true)

    val timerVolumeRampSeconds: Pref<Int> =
        intPref("default_timer_volume_ramp_seconds", 0).clampedTo(ClockLimits.VOLUME_RAMP_SECONDS)

    val dismissChallenge: Pref<DismissChallenge> =
        enumPref("default_dismiss_challenge", DismissChallenge.NONE)

    /**
     * How long a ringing alarm, and a finished timer, keep going before they
     * stop on their own (#17): minutes, or [SilenceAfter.NEVER], sanitised both
     * ways through [SilenceAfter.sanitise]. An absent key reads as v1's fixed
     * ten minutes, so an upgrade changes nothing.
     */
    val alarmSilenceAfterMinutes: Pref<Int> =
        intPref("default_alarm_silence_after_minutes", SilenceAfter.DEFAULT_MINUTES)
            .map(decode = SilenceAfter::sanitise, encode = SilenceAfter::sanitise)

    val timerSilenceAfterMinutes: Pref<Int> =
        intPref("default_timer_silence_after_minutes", SilenceAfter.DEFAULT_MINUTES)
            .map(decode = SilenceAfter::sanitise, encode = SilenceAfter::sanitise)

    /** No `default_` prefix: no alarm overrides it. */
    val volumeButtons: Pref<VolumeButtonAction> =
        enumPref("volume_buttons_while_ringing", VolumeButtonAction.CONTROL_VOLUME)

    /** Normalised through [Zones] both ways, so a zone the device dropped reads as absent. */
    val homeZoneId: Pref<String?> = nullableStringPref("home_zone_id")
        .map(decode = Zones::normalise, encode = Zones::normalise)

    /**
     * The world clock tab's readouts to the second, with a second hand on the
     * face (#23). Off by default: it is what makes the tab wake every second
     * rather than every minute. Not part of `ClockDefaults`, which alarms and
     * timers inherit from, so flipping it re-emits nothing they watch.
     */
    val worldClockSeconds: Pref<Boolean> = booleanPref("world_clock_show_seconds", false)

    /**
     * The world clock tab's home as a row like the cities' rather than the
     * analog face (#29). Off by default. Not part of `ClockDefaults`, for the
     * same reason as [worldClockSeconds].
     */
    val compactHomeClock: Pref<Boolean> = booleanPref("world_clock_compact_home", false)

    /**
     * How a timer's length is typed (#31): the keypad, or text fields on the
     * device keyboard. Not part of `ClockDefaults`, for the same reason as
     * [worldClockSeconds]: no alarm or timer watches it.
     */
    val timerInput: Pref<TimerInput> = enumPref("timer_input", TimerInput.KEYPAD)

    /**
     * Whether a ringing alarm or timer opens its screen over another app
     * rather than as a heads-up. Off by default, and only in effect while the
     * "display over other apps" permission is granted. Stored only once that
     * permission is, and cleared when the settings screen finds it gone, so a
     * restore that brings the value back without the permission cannot leave
     * the feature waiting to switch itself on. Not in Clockula's own backup
     * file, since the permission does not travel with it.
     */
    val ringOverOtherApps: Pref<Boolean> = booleanPref("ring_screen_over_other_apps", false)

    /**
     * The World clock tab's temporary local-time row while the device is in a
     * zone whose time differs from home (#24). On by default, as Google Clock's
     * automatic home clock is.
     */
    val automaticLocalClock: Pref<Boolean> = booleanPref("automatic_local_clock", true)

    /**
     * The first day of the week (#30), under Calendula's key name. Absent means
     * [WeekStartPref.Auto], so an upgrade keeps the locale's week. Not a clock
     * default either: no alarm overrides it.
     */
    val weekStart: Pref<WeekStartPref> =
        nullableStringPref("week_start").map(decode = WeekStartPref::parse, encode = { it.storageValue })

    /** 应用设计风格：默认 Miuix，可热切换至 MD3。 */
    val designStyle: Pref<DesignStyle> = enumPref("design_style", DesignStyle.MIUIX)

    /** 液态玻璃开关（仅在 Miuix 且 API 33+ 时实际生效，默认关闭）。 */
    val liquidGlass: Pref<Boolean> = booleanPref("liquid_glass", false)

    /** Miuix 模式独立动态取色开关（默认关闭，保留 HyperOS 原生蓝配色；MD3 仍沿用 AppearancePrefs.dynamicColor）。 */
    val miuixDynamicColor: Pref<Boolean> = booleanPref("miuix_dynamic_color", false)

    /** 全局闹钟高级自定义规则树 JSON（存储于设备保护存储，支持 Direct Boot 首次解锁前求值）。 */
    val globalAlarmProgramJson: Pref<String?> = nullableStringPref("global_alarm_program_json").blankAsAbsent()

    /** 节假日与调休在线同步配置（默认纯离线内置表，关闭自动同步）。 */
    val holidaySyncUrl: Pref<String?> = nullableStringPref("holiday_sync_url").blankAsAbsent()
    val holidayAutoSync: Pref<Boolean> = booleanPref("holiday_auto_sync", false)
    val holidayLastSyncMillis: Pref<Long> = longPref("holiday_last_sync_millis", 0L)
    val holidayCalendarIds: Pref<Set<Long>> = stringPref("holiday_calendar_ids", "").map(
        decode = { raw -> raw.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet() },
        encode = { set -> set.sorted().joinToString(",") },
    )
    val holidayOffKeywords: Pref<String> = stringPref("holiday_off_keywords", HolidayDefaults.DEFAULT_OFF_KEYWORDS)
    val holidayWorkKeywords: Pref<String> = stringPref("holiday_work_keywords", HolidayDefaults.DEFAULT_WORK_KEYWORDS)

    private fun Pref<Int>.clampedTo(range: IntRange): Pref<Int> =
        map(decode = { it.coerceIn(range) }, encode = { it.coerceIn(range) })

    private fun Pref<String?>.blankAsAbsent(): Pref<String?> {
        val trim: (String?) -> String? = { it?.trim()?.takeIf(String::isNotEmpty) }
        return map(decode = trim, encode = trim)
    }
}
