package de.jeanlucmakiola.clockula.data.prefs

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import de.jeanlucmakiola.clockula.data.repeat.GlobalAlarmProgramCodec
import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.WeekStartPref
import de.jeanlucmakiola.clockula.domain.alarm.VolumeButtonAction
import de.jeanlucmakiola.clockula.domain.backup.BackupSettings
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeEffects
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeSettings
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAlarmProgram
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.domain.timer.TimerInput
import de.jeanlucmakiola.clockula.domain.timer.TimerPresets
import de.jeanlucmakiola.floret.prefs.ActionStyle
import de.jeanlucmakiola.floret.prefs.Appearance
import de.jeanlucmakiola.floret.prefs.AppearancePrefs
import de.jeanlucmakiola.floret.prefs.LayoutDensity
import de.jeanlucmakiola.floret.prefs.PrefStore
import de.jeanlucmakiola.floret.prefs.ThemeMode
import de.jeanlucmakiola.floret.prefs.appearance
import de.jeanlucmakiola.floret.prefs.set
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlin.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Clockula's app preferences: the appearance choices (M1) and the clock
 * defaults every alarm and timer inherits (M2). The stopwatch's running state
 * lives next door in `StopwatchStateStore`.
 */
@Singleton
class SettingsPrefs @Inject constructor(private val store: PrefStore) {

    // Built once, not per access: a collector keyed on the flow instance (as
    // `collectAsStateWithLifecycle` is) would otherwise tear down and restart
    // the DataStore collection on every recomposition.
    val appearance: Flow<Appearance> = store.appearance()

    val themeMode: Flow<ThemeMode> = store.flow(AppearancePrefs.themeMode)

    val dynamicColor: Flow<Boolean> = store.flow(AppearancePrefs.dynamicColor)

    suspend fun setThemeMode(mode: ThemeMode) = store.set(AppearancePrefs.themeMode, mode)

    suspend fun setDynamicColor(enabled: Boolean) = store.set(AppearancePrefs.dynamicColor, enabled)

    suspend fun setDensity(density: LayoutDensity) = store.set(AppearancePrefs.density, density)

    suspend fun setActionStyle(style: ActionStyle) = store.set(AppearancePrefs.actionStyle, style)

    suspend fun setReduceMotion(enabled: Boolean) = store.set(AppearancePrefs.reduceMotion, enabled)

    // --- clock defaults (M2) ---

    /**
     * Distinct-until-changed; built once, for the same reason [appearance] is.
     * Composed from the individual keys rather than one snapshot read, so a
     * write to an unrelated preference cannot re-emit it.
     */
    val defaults: Flow<ClockDefaults> = combine(
        combine(
            store.flow(ClockPrefs.snoozeMinutes),
            store.flow(ClockPrefs.snoozeLimit),
            store.flow(ClockPrefs.vibrate),
            store.flow(ClockPrefs.volumeRampSeconds),
            store.flow(ClockPrefs.dismissChallenge),
        ) { snoozeMinutes, snoozeLimit, vibrate, volumeRampSeconds, dismissChallenge ->
            ClockDefaults(
                snoozeMinutes = snoozeMinutes,
                snoozeLimit = snoozeLimit,
                vibrate = vibrate,
                volumeRampSeconds = volumeRampSeconds,
                dismissChallenge = dismissChallenge,
            )
        },
        combine(
            store.flow(ClockPrefs.alarmSilenceAfterMinutes),
            store.flow(ClockPrefs.timerSilenceAfterMinutes),
            store.flow(ClockPrefs.volumeButtons),
        ) { alarmMinutes, timerMinutes, volumeButtons -> Triple(alarmMinutes, timerMinutes, volumeButtons) },
        combine(
            store.flow(ClockPrefs.timerRingtoneUri),
            store.flow(ClockPrefs.timerVibrate),
            store.flow(ClockPrefs.timerVolumeRampSeconds),
        ) { timerRingtoneUri, timerVibrate, timerVolumeRampSeconds ->
            Triple(timerRingtoneUri, timerVibrate, timerVolumeRampSeconds)
        },
        combine(
            store.flow(ClockPrefs.alarmRingtoneUri),
            store.flow(ClockPrefs.homeZoneId),
            store.flow(ClockPrefs.automaticLocalClock),
        ) { alarmRingtoneUri, homeZoneId, automaticLocalClock ->
            Triple(alarmRingtoneUri, homeZoneId, automaticLocalClock)
        },
    ) { partial, (alarmSilenceAfter, timerSilenceAfter, volumeButtons), (timerRingtoneUri, timerVibrate, timerVolumeRampSeconds), (alarmRingtoneUri, homeZoneId, automaticLocalClock) ->
        partial.copy(
            alarmRingtoneUri = alarmRingtoneUri,
            timerRingtoneUri = timerRingtoneUri,
            timerVibrate = timerVibrate,
            timerVolumeRampSeconds = timerVolumeRampSeconds,
            homeZoneId = homeZoneId,
            alarmSilenceAfterMinutes = alarmSilenceAfter,
            timerSilenceAfterMinutes = timerSilenceAfter,
            volumeButtons = volumeButtons,
            automaticLocalClock = automaticLocalClock,
        )
    }.distinctUntilChanged()

    suspend fun currentDefaults(): ClockDefaults = defaults.first()

    /**
     * Restore every backed-up preference in one DataStore transaction, each
     * through its own [de.jeanlucmakiola.floret.prefs.Pref], so a restored value
     * is clamped and encoded exactly as its setter would store it.
     */
    suspend fun applyBackup(backup: BackupSettings) {
        store.edit { prefs ->
            prefs[AppearancePrefs.themeMode] = backup.themeMode
            prefs[AppearancePrefs.dynamicColor] = backup.dynamicColor
            prefs[AppearancePrefs.density] = backup.density
            prefs[AppearancePrefs.actionStyle] = backup.actionStyle
            prefs[AppearancePrefs.reduceMotion] = backup.reduceMotion
            prefs[ClockPrefs.designStyle] = backup.designStyle
            prefs[ClockPrefs.liquidGlass] = backup.liquidGlass
            prefs[ClockPrefs.miuixDynamicColor] = backup.miuixDynamicColor
            prefs[ClockPrefs.globalAlarmProgramJson] = backup.globalAlarmProgramJson
            prefs[ClockPrefs.holidaySyncUrl] = backup.holidaySyncUrl
            prefs[ClockPrefs.holidayAutoSync] = backup.holidayAutoSync
            prefs[ClockPrefs.holidayOffKeywords] = backup.holidayOffKeywords
            prefs[ClockPrefs.holidayWorkKeywords] = backup.holidayWorkKeywords
            prefs[ClockPrefs.snoozeMinutes] = backup.defaults.snoozeMinutes
            prefs[ClockPrefs.snoozeLimit] = backup.defaults.snoozeLimit
            prefs[ClockPrefs.vibrate] = backup.defaults.vibrate
            prefs[ClockPrefs.volumeRampSeconds] = backup.defaults.volumeRampSeconds
            prefs[ClockPrefs.alarmRingtoneUri] = backup.defaults.alarmRingtoneUri
            prefs[ClockPrefs.timerRingtoneUri] = backup.defaults.timerRingtoneUri
            prefs[ClockPrefs.timerVibrate] = backup.defaults.timerVibrate
            prefs[ClockPrefs.timerVolumeRampSeconds] = backup.defaults.timerVolumeRampSeconds
            prefs[ClockPrefs.dismissChallenge] = backup.defaults.dismissChallenge
            prefs[ClockPrefs.homeZoneId] = backup.defaults.homeZoneId
            prefs[ClockPrefs.alarmSilenceAfterMinutes] = backup.defaults.alarmSilenceAfterMinutes
            prefs[ClockPrefs.timerSilenceAfterMinutes] = backup.defaults.timerSilenceAfterMinutes
            prefs[ClockPrefs.volumeButtons] = backup.defaults.volumeButtons
            prefs[ClockPrefs.automaticLocalClock] = backup.defaults.automaticLocalClock
            prefs[ClockPrefs.worldClockSeconds] = backup.worldClockSeconds
            prefs[ClockPrefs.weekStart] = backup.weekStart
            prefs[ClockPrefs.compactHomeClock] = backup.compactHomeClock
            prefs[ClockPrefs.timerInput] = backup.timerInput
            prefs[TimerPrefs.presets] = backup.timerPresets
            // Absent from a file written before bedtime existed: keep it.
            backup.bedtime?.let { prefs.putBedtime(it) }
            prefs[TimerPrefs.quickTileDuration] = backup.quickTileDuration
        }
    }

    suspend fun setSnoozeMinutes(minutes: Int) = store.set(ClockPrefs.snoozeMinutes, minutes)

    suspend fun setSnoozeLimit(limit: Int) = store.set(ClockPrefs.snoozeLimit, limit)

    suspend fun setVibrate(enabled: Boolean) = store.set(ClockPrefs.vibrate, enabled)

    suspend fun setVolumeRampSeconds(seconds: Int) = store.set(ClockPrefs.volumeRampSeconds, seconds)

    suspend fun setAlarmRingtoneUri(uri: String?) = store.set(ClockPrefs.alarmRingtoneUri, uri)

    suspend fun setTimerRingtoneUri(uri: String?) = store.set(ClockPrefs.timerRingtoneUri, uri)

    suspend fun setTimerVibrate(enabled: Boolean) = store.set(ClockPrefs.timerVibrate, enabled)

    /**
     * Gives the timers' vibration a value of its own, once (#22): the alarm
     * default, which is what every timer vibrated by until then. From here on
     * the two move apart. A no-op once the key exists.
     */
    suspend fun settleTimerVibrate() {
        store.edit { prefs ->
            // Raw keys for the reads: the kit reads a Pref only from a store, not
            // from a transaction's preferences. Both are plain boolean prefs.
            if (booleanPreferencesKey(ClockPrefs.timerVibrate.name) in prefs) return@edit
            prefs[ClockPrefs.timerVibrate] =
                prefs[booleanPreferencesKey(ClockPrefs.vibrate.name)] ?: ClockPrefs.vibrate.default
        }
    }

    suspend fun setTimerVolumeRampSeconds(seconds: Int) = store.set(ClockPrefs.timerVolumeRampSeconds, seconds)

    suspend fun setDismissChallenge(challenge: DismissChallenge) =
        store.set(ClockPrefs.dismissChallenge, challenge)

    suspend fun setAlarmSilenceAfterMinutes(minutes: Int) =
        store.set(ClockPrefs.alarmSilenceAfterMinutes, minutes)

    suspend fun setTimerSilenceAfterMinutes(minutes: Int) =
        store.set(ClockPrefs.timerSilenceAfterMinutes, minutes)

    suspend fun setVolumeButtons(action: VolumeButtonAction) = store.set(ClockPrefs.volumeButtons, action)

    suspend fun setHomeZoneId(zoneId: String?) = store.set(ClockPrefs.homeZoneId, zoneId)

    suspend fun setAutomaticLocalClock(enabled: Boolean) =
        store.set(ClockPrefs.automaticLocalClock, enabled)

    // --- world clock display (#23) ---

    /** Its own flow, distinct-until-changed, so the clock defaults' watchers never see it move. */
    val worldClockSeconds: Flow<Boolean> = store.flow(ClockPrefs.worldClockSeconds)

    suspend fun setWorldClockSeconds(enabled: Boolean) = store.set(ClockPrefs.worldClockSeconds, enabled)

    // --- week start (#30) ---

    /** Its own flow, like [worldClockSeconds]: nothing an alarm or timer inherits depends on it. */
    val weekStart: Flow<WeekStartPref> = store.flow(ClockPrefs.weekStart)

    suspend fun setWeekStart(pref: WeekStartPref) = store.set(ClockPrefs.weekStart, pref)

    // --- compact home clock (#29) ---

    /** Its own flow, as [worldClockSeconds] is (#29). */
    val compactHomeClock: Flow<Boolean> = store.flow(ClockPrefs.compactHomeClock)

    suspend fun setCompactHomeClock(enabled: Boolean) = store.set(ClockPrefs.compactHomeClock, enabled)

    // --- timer input (#31) ---

    /** Its own flow, as [compactHomeClock] is. */
    val timerInput: Flow<TimerInput> = store.flow(ClockPrefs.timerInput)

    suspend fun setTimerInput(input: TimerInput) = store.set(ClockPrefs.timerInput, input)

    // --- ring screen over other apps ---

    val ringOverOtherApps: Flow<Boolean> = store.flow(ClockPrefs.ringOverOtherApps)

    suspend fun setRingOverOtherApps(enabled: Boolean) = store.set(ClockPrefs.ringOverOtherApps, enabled)

    // --- timer presets (M6) ---

    /**
     * The app-wide quick-start durations, sanitised on read as well as on write
     * (D13). Absent means [de.jeanlucmakiola.clockula.domain.timer.TimerPresets.BUILT_IN];
     * an explicitly empty value means the user removed them all and is honoured.
     */
    val timerPresets: Flow<List<Duration>> = store.flow(TimerPrefs.presets)

    suspend fun setTimerPresets(values: List<Duration>) = store.set(TimerPrefs.presets, values)

    /** Through [PrefStore.update], so two concurrent edits cannot swallow each other. */
    suspend fun addTimerPreset(value: Duration) {
        store.update(TimerPrefs.presets) { TimerPresets.plus(it, value) }
    }

    suspend fun removeTimerPreset(value: Duration) {
        store.update(TimerPrefs.presets) { TimerPresets.minus(it, value) }
    }

    // --- bedtime (issue #1) ---

    /** Distinct-until-changed, composed from the individual keys like [defaults]. */
    val bedtime: Flow<BedtimeSettings> = combine(
        combine(
            store.flow(BedtimePrefs.enabled),
            store.flow(BedtimePrefs.bedtime),
            store.flow(BedtimePrefs.wakeTime),
            store.flow(BedtimePrefs.days),
            store.flow(BedtimePrefs.reminderMinutes),
        ) { enabled, bedtime, wakeTime, days, reminderMinutes ->
            BedtimeSettings(
                enabled = enabled,
                bedtime = bedtime,
                wakeTime = wakeTime,
                days = days,
                reminderMinutes = reminderMinutes,
            )
        },
        store.flow(BedtimePrefs.grayscale),
        store.flow(BedtimePrefs.dimWallpaper),
        store.flow(BedtimePrefs.darkTheme),
        store.flow(BedtimePrefs.hideAlwaysOnDisplay),
    ) { partial, grayscale, dimWallpaper, darkTheme, hideAlwaysOnDisplay ->
        partial.copy(
            effects = BedtimeEffects(
                grayscale = grayscale,
                dimWallpaper = dimWallpaper,
                darkTheme = darkTheme,
                hideAlwaysOnDisplay = hideAlwaysOnDisplay,
            ),
        )
    }.distinctUntilChanged()

    suspend fun currentBedtime(): BedtimeSettings = bedtime.first()

    /** Every bedtime key in one transaction. `BedtimeEngine` is the only writer. */
    suspend fun setBedtime(settings: BedtimeSettings) {
        store.edit { prefs -> prefs.putBedtime(settings) }
    }

    suspend fun bedtimeAppliedActive(): Boolean = store.get(BedtimePrefs.appliedActive)

    suspend fun setBedtimeAppliedActive(active: Boolean) = store.set(BedtimePrefs.appliedActive, active)

    suspend fun bedtimeRuleStale(): Boolean = store.get(BedtimePrefs.ruleStale)

    suspend fun setBedtimeRuleStale(stale: Boolean) = store.set(BedtimePrefs.ruleStale, stale)

    suspend fun bedtimeStateOwed(): Boolean = store.get(BedtimePrefs.stateOwed)

    suspend fun setBedtimeStateOwed(owed: Boolean) = store.set(BedtimePrefs.stateOwed, owed)

    private fun MutablePreferences.putBedtime(settings: BedtimeSettings) {
        this[BedtimePrefs.enabled] = settings.enabled
        this[BedtimePrefs.bedtime] = settings.bedtime
        this[BedtimePrefs.wakeTime] = settings.wakeTime
        this[BedtimePrefs.days] = settings.days
        this[BedtimePrefs.reminderMinutes] = settings.reminderMinutes
        this[BedtimePrefs.grayscale] = settings.effects.grayscale
        this[BedtimePrefs.dimWallpaper] = settings.effects.dimWallpaper
        this[BedtimePrefs.darkTheme] = settings.effects.darkTheme
        this[BedtimePrefs.hideAlwaysOnDisplay] = settings.effects.hideAlwaysOnDisplay
    }

    // --- design style & liquid glass ---

    val designStyle: Flow<DesignStyle> = store.flow(ClockPrefs.designStyle)

    suspend fun setDesignStyle(style: DesignStyle) = store.set(ClockPrefs.designStyle, style)

    val liquidGlass: Flow<Boolean> = store.flow(ClockPrefs.liquidGlass)

    suspend fun setLiquidGlass(enabled: Boolean) = store.set(ClockPrefs.liquidGlass, enabled)

    val miuixDynamicColor: Flow<Boolean> = store.flow(ClockPrefs.miuixDynamicColor)

    suspend fun setMiuixDynamicColor(enabled: Boolean) = store.set(ClockPrefs.miuixDynamicColor, enabled)

    val globalAlarmProgramJson: Flow<String?> = store.flow(ClockPrefs.globalAlarmProgramJson)

    val globalAlarmProgram: Flow<GlobalAlarmProgram> = globalAlarmProgramJson
        .map(GlobalAlarmProgramCodec::decodeOrEmpty)
        .distinctUntilChanged()

    suspend fun setGlobalAlarmProgram(program: GlobalAlarmProgram) =
        store.set(ClockPrefs.globalAlarmProgramJson, GlobalAlarmProgramCodec.encode(program))

    suspend fun currentGlobalAlarmProgram(): GlobalAlarmProgram = globalAlarmProgram.first()

    // --- holidays & smart workday sync ---

    val holidaySyncUrl: Flow<String?> = store.flow(ClockPrefs.holidaySyncUrl)
    suspend fun setHolidaySyncUrl(url: String?) = store.set(ClockPrefs.holidaySyncUrl, url)

    val holidayAutoSync: Flow<Boolean> = store.flow(ClockPrefs.holidayAutoSync)
    suspend fun setHolidayAutoSync(enabled: Boolean) = store.set(ClockPrefs.holidayAutoSync, enabled)

    val holidayLastSyncMillis: Flow<Long> = store.flow(ClockPrefs.holidayLastSyncMillis)
    suspend fun setHolidayLastSyncMillis(millis: Long) = store.set(ClockPrefs.holidayLastSyncMillis, millis)

    val holidayCalendarIds: Flow<Set<Long>> = store.flow(ClockPrefs.holidayCalendarIds)
    suspend fun setHolidayCalendarIds(ids: Set<Long>) = store.set(ClockPrefs.holidayCalendarIds, ids)

    val holidayOffKeywords: Flow<String> = store.flow(ClockPrefs.holidayOffKeywords)
    suspend fun setHolidayOffKeywords(keywords: String) = store.set(ClockPrefs.holidayOffKeywords, keywords)

    val holidayWorkKeywords: Flow<String> = store.flow(ClockPrefs.holidayWorkKeywords)
    suspend fun setHolidayWorkKeywords(keywords: String) = store.set(ClockPrefs.holidayWorkKeywords, keywords)

    // --- quick-timer tile (#26) ---

    /** What the quick-timer Quick Settings tile starts; bounded as the quick-timer widget's duration is. */
    val quickTileDuration: Flow<Duration> = store.flow(TimerPrefs.quickTileDuration)

    suspend fun setQuickTileDuration(value: Duration) = store.set(TimerPrefs.quickTileDuration, value)

    // --- first-launch bookkeeping (M4) ---

    /**
     * Whether the POST_NOTIFICATIONS request has already been shown once.
     * Distinct-until-changed through [PrefStore.flow], so writing an unrelated
     * preference does not re-emit it.
     */
    val notificationPermissionAsked: Flow<Boolean> = store.flow(UiPrefs.notificationPermissionAsked)

    suspend fun markNotificationPermissionAsked() =
        store.set(UiPrefs.notificationPermissionAsked, true)
}
