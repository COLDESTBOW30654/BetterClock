package de.jeanlucmakiola.clockula.data.prefs

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import de.jeanlucmakiola.floret.prefs.set

/**
 * Gives an install from before #22 a timer-vibrate setting that keeps its
 * timers doing what they did: until then a timer vibrated exactly when the
 * alarm default did, so that is the value written. Only a fresh install gets
 * the setting's own default, off.
 *
 * Fresh means both: the package was never updated ([isFreshInstall], from the
 * package manager) **and** the store is empty. The first alone would take an
 * Auto Backup restore onto a new device for fresh; the second alone would take
 * an updated install whose store was replaced after corruption, or never
 * written, for fresh. Either mistake silently stops someone's timers buzzing,
 * so when in doubt this keeps the old behaviour.
 *
 * The value is always written, the default included, so this runs once.
 */
internal class TimerVibrateMigration(
    private val isFreshInstall: () -> Boolean,
) : DataMigration<Preferences> {

    private val timerVibrateKey = booleanPreferencesKey(ClockPrefs.timerVibrate.name)
    private val alarmVibrateKey = booleanPreferencesKey(ClockPrefs.vibrate.name)

    override suspend fun shouldMigrate(currentData: Preferences): Boolean = timerVibrateKey !in currentData

    override suspend fun migrate(currentData: Preferences): Preferences {
        val inherited = if (currentData.asMap().isEmpty() && isFreshInstall()) {
            ClockPrefs.timerVibrate.default
        } else {
            currentData[alarmVibrateKey] ?: ClockPrefs.vibrate.default
        }
        return currentData.toMutablePreferences().apply { this[ClockPrefs.timerVibrate] = inherited }
    }

    override suspend fun cleanUp() = Unit
}
