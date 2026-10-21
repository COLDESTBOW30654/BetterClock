package de.jeanlucmakiola.clockula.timer

/**
 * The timer path's actions, extras and `PendingIntent` request codes, spelled
 * once and asserted distinct from the alarm path's — a shared request code is
 * how one `PendingIntent` silently eats another's extras (D16).
 */
object TimerIntents {
    private const val PREFIX = "de.jeanlucmakiola.clockula."

    const val ACTION_EXPIRY: String = PREFIX + "action.TIMER_EXPIRY"
    const val ACTION_PAUSE: String = PREFIX + "action.TIMER_PAUSE"
    const val ACTION_RESUME: String = PREFIX + "action.TIMER_RESUME"
    const val ACTION_RESET: String = PREFIX + "action.TIMER_RESET"
    const val ACTION_ADD_TIME: String = PREFIX + "action.TIMER_ADD_TIME"
    const val ACTION_SHOW_TIMERS: String = PREFIX + "action.SHOW_TIMERS"
    const val ACTION_SERVICE_STOP: String = PREFIX + "action.TIMER_SERVICE_STOP"

    const val EXTRA_TIMER_ID: String = PREFIX + "extra.TIMER_ID"

    const val REQUEST_EXPIRY: Int = 11
    const val REQUEST_SHOW: Int = 12
    const val REQUEST_PAUSE: Int = 13
    const val REQUEST_RESUME: Int = 14
    const val REQUEST_RESET: Int = 15
    const val REQUEST_ADD_TIME: Int = 16
    const val REQUEST_RING: Int = 17

    val ALL_REQUEST_CODES: List<Int> = listOf(
        REQUEST_EXPIRY,
        REQUEST_SHOW,
        REQUEST_PAUSE,
        REQUEST_RESUME,
        REQUEST_RESET,
        REQUEST_ADD_TIME,
        REQUEST_RING,
    )

    /** base * 100_000 + (timerId % 100_000) — the stride `RingNotifications` already uses. */
    fun requestCodeFor(base: Int, timerId: Long): Int =
        base * REQUEST_CODE_STRIDE + (timerId % REQUEST_CODE_STRIDE).toInt()

    /** Keeps a derived code clear of every raw slot code in either object. */
    private const val REQUEST_CODE_STRIDE = 100_000
}
