package de.jeanlucmakiola.clockula.data.prefs

import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.timer.TimerPresets
import de.jeanlucmakiola.floret.prefs.Appearance
import de.jeanlucmakiola.floret.prefs.AppearancePrefs
import de.jeanlucmakiola.floret.prefs.PrefStore
import de.jeanlucmakiola.floret.prefs.ThemeMode
import de.jeanlucmakiola.floret.prefs.appearance
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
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
        store.flow(ClockPrefs.alarmRingtoneUri),
        store.flow(ClockPrefs.timerRingtoneUri),
        store.flow(ClockPrefs.timerDurationMillis),
        store.flow(ClockPrefs.homeZoneId),
    ) { partial, alarmRingtoneUri, timerRingtoneUri, timerDuration, homeZoneId ->
        partial.copy(
            alarmRingtoneUri = alarmRingtoneUri,
            timerRingtoneUri = timerRingtoneUri,
            timerDuration = timerDuration,
            homeZoneId = homeZoneId,
        )
    }.distinctUntilChanged()

    suspend fun currentDefaults(): ClockDefaults = defaults.first()

    suspend fun setSnoozeMinutes(minutes: Int) = store.set(ClockPrefs.snoozeMinutes, minutes)

    suspend fun setSnoozeLimit(limit: Int) = store.set(ClockPrefs.snoozeLimit, limit)

    suspend fun setVibrate(enabled: Boolean) = store.set(ClockPrefs.vibrate, enabled)

    suspend fun setVolumeRampSeconds(seconds: Int) = store.set(ClockPrefs.volumeRampSeconds, seconds)

    suspend fun setAlarmRingtoneUri(uri: String?) = store.set(ClockPrefs.alarmRingtoneUri, uri)

    suspend fun setTimerRingtoneUri(uri: String?) = store.set(ClockPrefs.timerRingtoneUri, uri)

    suspend fun setDismissChallenge(challenge: DismissChallenge) =
        store.set(ClockPrefs.dismissChallenge, challenge)

    suspend fun setTimerDuration(duration: Duration) = store.set(ClockPrefs.timerDurationMillis, duration)

    suspend fun setHomeZoneId(zoneId: String?) = store.set(ClockPrefs.homeZoneId, zoneId)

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
