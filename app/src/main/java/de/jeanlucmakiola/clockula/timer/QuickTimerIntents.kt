package de.jeanlucmakiola.clockula.timer

/** The quick-timer widget's start action: a fresh, transient timer at its configured duration. */
object QuickTimerIntents {
    private const val PREFIX = "de.jeanlucmakiola.clockula."

    const val ACTION_START: String = PREFIX + "action.QUICK_TIMER_START"
    const val EXTRA_DURATION_MILLIS: String = PREFIX + "extra.QUICK_TIMER_DURATION_MILLIS"

    /** The widget instance that asked, so the timer it started can be shown on it. */
    const val EXTRA_APP_WIDGET_ID: String = PREFIX + "extra.QUICK_TIMER_APP_WIDGET_ID"
}
