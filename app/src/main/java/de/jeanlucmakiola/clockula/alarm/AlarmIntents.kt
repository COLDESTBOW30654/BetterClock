package de.jeanlucmakiola.clockula.alarm

/**
 * The actions, extras and `PendingIntent` request codes, spelled once. Two
 * PendingIntents sharing a request code silently overwrite each other, which is
 * how an internal backstop eats a user's next alarm — so the codes are declared
 * together and asserted to be distinct.
 */
object AlarmIntents {
    private const val PREFIX = "de.jeanlucmakiola.clockula."

    const val ACTION_FIRE: String = PREFIX + "action.ALARM_FIRE"
    const val ACTION_AUTO_SILENCE: String = PREFIX + "action.ALARM_AUTO_SILENCE"
    const val ACTION_SNOOZE: String = PREFIX + "action.ALARM_SNOOZE"
    const val ACTION_DISMISS: String = PREFIX + "action.ALARM_DISMISS"

    /** The upcoming-alarm window opening: re-resolve and post the notices (#16). */
    const val ACTION_UPCOMING_CHECK: String = PREFIX + "action.ALARM_UPCOMING_CHECK"

    /** The upcoming notification's Dismiss, which carries [EXTRA_FIRE_AT] (#16). */
    const val ACTION_DISMISS_UPCOMING: String = PREFIX + "action.ALARM_DISMISS_UPCOMING"

    /** The user swiped the upcoming notification away; it carries [EXTRA_FIRE_AT] (#16). */
    const val ACTION_UPCOMING_SWIPED: String = PREFIX + "action.ALARM_UPCOMING_SWIPED"

    /** Internal: "show me the alarms tab", the transport for `SHOW_ALARMS` and the next-alarm show intent. */
    const val ACTION_SHOW_ALARMS: String = PREFIX + "action.SHOW_ALARMS"

    const val EXTRA_ALARM_ID: String = PREFIX + "extra.ALARM_ID"
    const val EXTRA_FIRE_AT: String = PREFIX + "extra.FIRE_AT"

    const val REQUEST_FIRE: Int = 1
    const val REQUEST_AUTO_SILENCE: Int = 2
    const val REQUEST_SHOW: Int = 3
    const val REQUEST_SNOOZE: Int = 4
    const val REQUEST_DISMISS: Int = 5
    const val REQUEST_REPOST: Int = 6
    const val REQUEST_UPCOMING_CHECK: Int = 7
    const val REQUEST_DISMISS_UPCOMING: Int = 8
    const val REQUEST_SHOW_UPCOMING: Int = 9
    const val REQUEST_UPCOMING_SWIPED: Int = 10

    val ALL_REQUEST_CODES: List<Int> = listOf(
        REQUEST_FIRE,
        REQUEST_AUTO_SILENCE,
        REQUEST_SHOW,
        REQUEST_SNOOZE,
        REQUEST_DISMISS,
        REQUEST_REPOST,
        REQUEST_UPCOMING_CHECK,
        REQUEST_DISMISS_UPCOMING,
        REQUEST_SHOW_UPCOMING,
        REQUEST_UPCOMING_SWIPED,
    )
}
