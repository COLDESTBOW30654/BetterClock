package de.jeanlucmakiola.clockula.data.prefs

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.floret.prefs.toEnum
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * The stopwatch's running state — a single record, in DataStore rather than
 * Room (docs/PLAN.md §5). Every value here is monotonic: no key holds a
 * wall-clock instant, because a stopwatch that spans a reboot has lost time
 * nobody can reconstruct and guessing at it would be a lie.
 *
 * The four keys are read and written as **one record**, not as four independent
 * `Pref`s: the state and its anchor only mean anything together, so a reader
 * must never see "RUNNING with no anchor" because a multi-key write was caught
 * half-done.
 */
object StopwatchPrefs {

    private val state = stringPreferencesKey("stopwatch_state")
    private val startedAtElapsed = longPreferencesKey("stopwatch_started_elapsed_millis")
    private val accumulated = longPreferencesKey("stopwatch_accumulated_millis")
    private val lastLapCumulative = longPreferencesKey("stopwatch_last_lap_cumulative_millis")

    /** One consistent snapshot to one record. Never throws: a bad value degrades. */
    fun read(prefs: Preferences): StopwatchRun = StopwatchRun(
        state = prefs[state].toEnum(StopwatchState.IDLE),
        accumulated = prefs.elapsed(accumulated),
        startedAtElapsedRealtime = prefs[startedAtElapsed]?.milliseconds,
        lastLapCumulative = prefs.elapsed(lastLapCumulative),
    )

    /**
     * The whole record into one [MutablePreferences], so [read] sees all of it
     * or none of it. An absent start anchor removes its key rather than storing
     * a sentinel for it.
     */
    fun write(prefs: MutablePreferences, run: StopwatchRun) {
        prefs[state] = run.state.name
        prefs[accumulated] = run.accumulated.clampedMillis()
        prefs[lastLapCumulative] = run.lastLapCumulative.clampedMillis()
        val startedAt = run.startedAtElapsedRealtime
        if (startedAt == null) prefs.remove(startedAtElapsed) else prefs[startedAtElapsed] = startedAt.inWholeMilliseconds
    }

    /** A stored elapsed value, clamped: a negative one is corruption, not a duration. */
    private fun Preferences.elapsed(key: Preferences.Key<Long>): Duration =
        (this[key] ?: 0L).coerceAtLeast(0L).milliseconds

    private fun Duration.clampedMillis(): Long = coerceAtLeast(Duration.ZERO).inWholeMilliseconds
}
