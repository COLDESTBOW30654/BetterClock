package de.jeanlucmakiola.clockula.ui.timers

/** The editor's route and the name its argument is declared under. */
internal object TimerRoutes {
    const val ARG_TIMER_ID: String = "timerId"
    const val EDITOR_PATTERN: String = "timers/edit/{timerId}"

    fun editor(timerId: Long): String = "timers/edit/$timerId"
}
