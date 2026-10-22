package de.jeanlucmakiola.clockula.bedtime

/**
 * The bedtime slot's broadcast. Internal and unexported, like the alarm's and
 * the timer's: only the PendingIntent this app created can deliver it.
 */
object BedtimeIntents {
    const val ACTION_SLOT: String = "de.jeanlucmakiola.clockula.bedtime.action.SLOT"

    /** Opens the bedtime screen, from the reminder notification. */
    const val ACTION_SHOW_BEDTIME: String = "de.jeanlucmakiola.clockula.action.SHOW_BEDTIME"

    /**
     * `NotificationManager.ACTION_AUTOMATIC_ZEN_RULE`: what Settings sends the
     * rule's configuration activity (`MainActivity`) when the user taps
     * "Clockula" on the mode's page. Spelled out so the shell's pure routing
     * table needs no Android import.
     */
    const val ACTION_AUTOMATIC_ZEN_RULE: String = "android.app.action.AUTOMATIC_ZEN_RULE"

    /**
     * Apart from every alarm and timer request code, although the explicit
     * receiver and the action already keep these PendingIntents distinct.
     */
    const val REQUEST_SLOT: Int = 40

    const val REQUEST_SHOW: Int = 41
}
