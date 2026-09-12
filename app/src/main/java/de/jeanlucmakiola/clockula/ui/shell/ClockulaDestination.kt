package de.jeanlucmakiola.clockula.ui.shell

import androidx.annotation.StringRes
import de.jeanlucmakiola.clockula.R

/** The shell's four top-level destinations, in tab order. No Compose types. */
enum class ClockulaDestination(val route: String, @StringRes val titleRes: Int) {
    ALARMS("alarms", R.string.tab_alarms),
    TIMERS("timers", R.string.tab_timers),
    STOPWATCH("stopwatch", R.string.tab_stopwatch),
    WORLD_CLOCK("world_clock", R.string.tab_world_clock),
}
