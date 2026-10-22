package de.jeanlucmakiola.clockula.ui.bedtime

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.bedtime.BedtimeEngine
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeEffects
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeSettings
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import javax.inject.Inject

/**
 * The bedtime screen. Every control writes at once through [BedtimeEngine],
 * which stores the change and applies it to the slot and the Do Not Disturb
 * rule — no Save button, as everywhere else in Settings (M5 D22).
 *
 * Do Not Disturb access is granted outside the app, so [refresh] re-reads it
 * on every `ON_RESUME`, and a change found there is applied straight away:
 * coming back from granting access creates the mode without waiting for the
 * system's broadcast.
 */
@HiltViewModel
class BedtimeViewModel @Inject internal constructor(
    private val engine: BedtimeEngine,
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {

    private val access = MutableStateFlow(engine.hasAccess())
    private val ruleId = MutableStateFlow(engine.ruleId())

    internal val state: StateFlow<BedtimeUiState> = combine(engine.bedtime, access, ruleId) { settings, access, ruleId ->
        BedtimeUiState.Loaded(
            settings = settings,
            hasAccess = access,
            supportsEffects = engine.supportsEffects,
            ruleId = ruleId,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), BedtimeUiState.Loading)

    fun refresh() {
        val granted = engine.hasAccess()
        val changed = granted != access.value
        access.value = granted
        appScope.launch {
            // Also when access was granted while this screen was closed and
            // the system's broadcast did not reach the app: no rule yet.
            // Read from the store, not from [state]: on a fresh screen that
            // is still Loading at the first resume.
            val enabled = engine.bedtime.first().enabled
            if (changed || (granted && enabled && engine.ruleId() == null)) {
                runCatching { engine.resync(refreshRule = true) }
            }
            ruleId.value = engine.ruleId()
        }
    }

    fun onEnabledChanged(enabled: Boolean) = update { it.copy(enabled = enabled) }

    fun onBedtimeChanged(hour: Int, minute: Int) = update { it.copy(bedtime = TimeOfDay(hour, minute)) }

    fun onWakeTimeChanged(hour: Int, minute: Int) = update { it.copy(wakeTime = TimeOfDay(hour, minute)) }

    /** The last night cannot be switched off: a schedule with no nights would never start. */
    fun onDayToggled(day: DayOfWeek) = update { current ->
        val days = if (day in current.days) current.days - day else current.days + day
        if (days.isRepeating) current.copy(days = days) else current
    }

    fun onReminderChanged(minutes: Int) = update { it.copy(reminderMinutes = minutes) }

    fun onGrayscaleChanged(on: Boolean) = updateEffects { it.copy(grayscale = on) }

    fun onDimWallpaperChanged(on: Boolean) = updateEffects { it.copy(dimWallpaper = on) }

    fun onDarkThemeChanged(on: Boolean) = updateEffects { it.copy(darkTheme = on) }

    fun onHideAlwaysOnDisplayChanged(on: Boolean) = updateEffects { it.copy(hideAlwaysOnDisplay = on) }

    private fun updateEffects(transform: (BedtimeEffects) -> BedtimeEffects) =
        update { it.copy(effects = transform(it.effects)) }

    /**
     * On the application scope, like the editors' writes: leaving the screen
     * right after a change must not cancel it between storing the settings
     * and arming the slot or creating the rule.
     */
    private fun update(transform: (BedtimeSettings) -> BedtimeSettings) {
        // Undispatched, so each change queues on the engine's (fair) lock in
        // the order the user made it: two quick taps cannot land reversed.
        appScope.launch(start = CoroutineStart.UNDISPATCHED) {
            runCatching { engine.update(transform) }
            ruleId.value = engine.ruleId()
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
