package de.jeanlucmakiola.clockula.ui.timers

/** The editor's and the setup screen's routes, and the editor's argument name. */
internal object TimerRoutes {
    const val ARG_TIMER_ID: String = "timerId"
    const val EDITOR_PATTERN: String = "timers/edit/{timerId}"

    /** No arguments: Start is the only thing that turns typed digits into a timer. */
    const val NEW: String = "timers/new"

    fun editor(timerId: Long): String = "timers/edit/$timerId"
}
