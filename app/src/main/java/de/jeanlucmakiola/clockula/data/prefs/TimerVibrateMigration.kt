package de.jeanlucmakiola.clockula.data.prefs

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import de.jeanlucmakiola.floret.prefs.set

/**
 * Gives an install from before #22 a timer-vibrate setting that keeps its
 * timers doing what they did: until then a timer vibrated exactly when the
 * alarm default did, so that is the value written. A fresh install — an empty
 * store, since anything that has run once has at least written its boot id —
 * gets the setting's own default, off.
 *
 * The value is always written, the default included, so this runs once: left
 * absent on a fresh install, the next launch would see a non-empty store and
 * copy the alarm default after all.
 */
internal object TimerVibrateMigration : DataMigration<Preferences> {

    private val timerVibrateKey = booleanPreferencesKey(ClockPrefs.timerVibrate.name)
    private val alarmVibrateKey = booleanPreferencesKey(ClockPrefs.vibrate.name)

    override suspend fun shouldMigrate(currentData: Preferences): Boolean = timerVibrateKey !in currentData

    override suspend fun migrate(currentData: Preferences): Preferences {
        val inherited = if (currentData.asMap().isEmpty()) {
            ClockPrefs.timerVibrate.default
        } else {
            currentData[alarmVibrateKey] ?: ClockPrefs.vibrate.default
        }
        return currentData.toMutablePreferences().apply { this[ClockPrefs.timerVibrate] = inherited }
    }

    override suspend fun cleanUp() = Unit
}
