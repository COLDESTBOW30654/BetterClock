package de.jeanlucmakiola.clockula.stopwatch

/**
 * The stopwatch path's actions and `PendingIntent` request codes. No extras and
 * no per-id stride: there is exactly one stopwatch, so a button has nothing to
 * identify (D16).
 */
object StopwatchIntents {
    private const val PREFIX = "de.jeanlucmakiola.clockula."

    const val ACTION_LAP: String = PREFIX + "action.STOPWATCH_LAP"
    const val ACTION_PAUSE: String = PREFIX + "action.STOPWATCH_PAUSE"
    const val ACTION_RESUME: String = PREFIX + "action.STOPWATCH_RESUME"
    const val ACTION_RESET: String = PREFIX + "action.STOPWATCH_RESET"
    const val ACTION_SHOW_STOPWATCH: String = PREFIX + "action.SHOW_STOPWATCH"
    const val ACTION_SERVICE_STOP: String = PREFIX + "action.STOPWATCH_SERVICE_STOP"

    const val REQUEST_SHOW: Int = 21
    const val REQUEST_LAP: Int = 22
    const val REQUEST_PAUSE: Int = 23
    const val REQUEST_RESUME: Int = 24
    const val REQUEST_RESET: Int = 25

    val ALL_REQUEST_CODES: List<Int> =
        listOf(REQUEST_SHOW, REQUEST_LAP, REQUEST_PAUSE, REQUEST_RESUME, REQUEST_RESET)
}
