package de.jeanlucmakiola.clockula.data.prefs

import de.jeanlucmakiola.clockula.domain.timer.TimerPresets
import de.jeanlucmakiola.clockula.domain.widget.parseQuickTimerDuration
import de.jeanlucmakiola.floret.prefs.Pref
import de.jeanlucmakiola.floret.prefs.nullableLongPref
import de.jeanlucmakiola.floret.prefs.nullableStringPref
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * The timer path's own on-disk keys. Both are single *records* rather than
 * lists of rows, which is why docs/PLAN.md §5 sends them here instead of to
 * Room — and it keeps the ring's volatile state out of M10's backup of a timer
 * (slice plan D13, D14).
 */
object TimerPrefs {

    /**
     * The app-wide quick-start durations, sanitised through [Pref.map] on read
     * as well as on write — exactly as every bounded value in [ClockPrefs] is.
     * An **absent** key means [TimerPresets.BUILT_IN]; an explicitly **empty**
     * value means the user removed them all and is honoured.
     */
    val presets: Pref<List<Duration>> = nullableStringPref("timer_presets").map(
        decode = { raw ->
            if (raw == null) TimerPresets.BUILT_IN else TimerPresets.sanitise(TimerPresets.decode(raw))
        },
        encode = { values -> TimerPresets.encode(TimerPresets.sanitise(values)) },
    )

    /**
     * When the current ring session began *sounding*. Wall clock, deliberately:
     * "how long has this been making noise" is a question a reboot must not
     * reset, which is why `alarm_states.ringing_since` is wall clock too. §5's
     * elapsed-realtime rule governs the countdown, not the ring's age.
     *
     * Null means no session, and writing null removes the key rather than
     * storing a sentinel for it.
     */
    val ringSoundingSince: Pref<Instant?> = nullableLongPref("timer_ring_sounding_since_millis").map(
        decode = { millis -> millis?.let(Instant::fromEpochMilliseconds) },
        encode = { instant -> instant?.toEpochMilliseconds() },
    )

    /**
     * The duration the quick-timer Quick Settings tile starts (#26). The
     * widget's own bounds and default (`QuickTimerWidgetSettings`), sanitised
     * on write as well as on read, so a stored value is always one the tile
     * can start. A setting, so it is in the backup.
     */
    val quickTileDuration: Pref<Duration> = nullableLongPref("quick_tile_duration_millis").map(
        decode = ::parseQuickTimerDuration,
        encode = { duration -> parseQuickTimerDuration(duration.inWholeMilliseconds).inWholeMilliseconds },
    )

    /**
     * The transient timer the quick-timer tile last started, so the tile can
     * show and control that one. Volatile state, like [ringSoundingSince]: it
     * names a row that is deleted on reset, and stays out of the backup.
     */
    val quickTileTimerId: Pref<Long?> = nullableLongPref("quick_tile_timer_id")
}
