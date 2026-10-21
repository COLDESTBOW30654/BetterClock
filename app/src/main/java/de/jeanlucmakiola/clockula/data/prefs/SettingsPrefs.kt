package de.jeanlucmakiola.clockula.data.prefs

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.backup.BackupSettings
import de.jeanlucmakiola.clockula.domain.timer.TimerPresets
import de.jeanlucmakiola.floret.prefs.Appearance
import de.jeanlucmakiola.floret.prefs.AppearancePrefs
import de.jeanlucmakiola.floret.prefs.PrefStore
import de.jeanlucmakiola.floret.prefs.ThemeMode
import de.jeanlucmakiola.floret.prefs.appearance
import de.jeanlucmakiola.floret.prefs.set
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
        combine(
            store.flow(ClockPrefs.timerRingtoneUri),
            store.flow(ClockPrefs.timerVibrate),
            store.flow(ClockPrefs.timerVolumeRampSeconds),
        ) { timerRingtoneUri, timerVibrate, timerVolumeRampSeconds ->
            Triple(timerRingtoneUri, timerVibrate, timerVolumeRampSeconds)
        },
        store.flow(ClockPrefs.alarmRingtoneUri),
        store.flow(ClockPrefs.homeZoneId),
    ) { partial, (timerRingtoneUri, timerVibrate, timerVolumeRampSeconds), alarmRingtoneUri, homeZoneId ->
        partial.copy(
            alarmRingtoneUri = alarmRingtoneUri,
            timerRingtoneUri = timerRingtoneUri,
            // Unsettled follows the alarm default, which is what it did before #22.
            timerVibrate = timerVibrate ?: partial.vibrate,
            timerVolumeRampSeconds = timerVolumeRampSeconds,
            homeZoneId = homeZoneId,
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
            prefs[TimerPrefs.presets] = backup.timerPresets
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
     * Gives the timers' vibration a value of its own, once (#22). Until then a
     * timer vibrated exactly when the alarm default said so, and an install
     * from before keeps that: the alarm default is copied, so changing it
     * later no longer drags the timers along. Only a fresh install starts with
     * it off: a [freshInstall] package *and* a store without a boot id, which
     * the engines write on every launch after this runs. Either signal alone
     * mistakes something for fresh (an Auto Backup restore brings the old
     * device's boot id; a store replaced after corruption is not a fresh
     * package), and that mistake would silently stop someone's timers buzzing.
     * The boot id rather than "empty" because the UI may write the store first.
     *
     * Best-effort by design: until it lands, and if it never does, the read
     * side's fallback keeps the old behaviour, so a failed write costs nothing.
     * Once settled it is one read; [freshInstall] is asked only when needed.
     */
    suspend fun settleTimerVibrate(freshInstall: () -> Boolean) {
        if (store.get(ClockPrefs.timerVibrate) != null) return
        // Asked outside the transaction: a binder call has no business holding
        // the store's write lock.
        val freshPackage = freshInstall()
        // One transaction, so nothing written meanwhile can make the snapshot
        // it decides on stale. Raw keys for the reads: the kit reads a Pref
        // only from a store, not from a transaction's preferences.
        store.edit { prefs ->
            val stored = prefs[stringPreferencesKey(ClockPrefs.timerVibrate.name)]
            // Settled meanwhile; a garbled value falls through and is replaced.
            if (stored?.toBooleanStrictOrNull() != null) return@edit
            val neverRan = stringPreferencesKey(SystemPrefs.lastBootId.name) !in prefs
            prefs[ClockPrefs.timerVibrate] = if (neverRan && freshPackage) {
                false
            } else {
                prefs[booleanPreferencesKey(ClockPrefs.vibrate.name)] ?: ClockPrefs.vibrate.default
            }
        }
    }

    suspend fun setTimerVolumeRampSeconds(seconds: Int) = store.set(ClockPrefs.timerVolumeRampSeconds, seconds)

    suspend fun setDismissChallenge(challenge: DismissChallenge) =
        store.set(ClockPrefs.dismissChallenge, challenge)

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
