package de.jeanlucmakiola.clockula.ui.shell

import androidx.annotation.StringRes
import de.jeanlucmakiola.clockula.R

/**
 * The shell's five top-level destinations, in tab order — which is also their
 * page order in the shell's pager. No Compose types.
 *
 * [key] is the tab's page key: stable and `Bundle`-saveable, so a tab's
 * `rememberSaveable` state is filed under it rather than under its position.
 */
enum class ClockulaDestination(val key: String, @StringRes val titleRes: Int) {
    ALARMS("alarms", R.string.tab_alarms),
    TIMERS("timers", R.string.tab_timers),
    STOPWATCH("stopwatch", R.string.tab_stopwatch),
    WORLD_CLOCK("world_clock", R.string.tab_world_clock),
    SETTINGS("settings", R.string.settings_title),
}
