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
     * The extras Settings puts on the rule's configuration activity
     * (`MainActivity`) when the user taps "Clockula" on the mode's page:
     * `NotificationManager.EXTRA_AUTOMATIC_RULE_ID` and
     * `ConditionProviderService.EXTRA_RULE_ID`. Settings sends no action with
     * them, only the explicit component, so their presence is the signal.
     * Spelled out so the shell's pure routing table needs no Android import.
     */
    val ZEN_RULE_EXTRAS: List<String> = listOf(
        "android.app.extra.AUTOMATIC_RULE_ID",
        "android.service.notification.extra.RULE_ID",
    )

    /**
     * Apart from every alarm and timer request code, although the explicit
     * receiver and the action already keep these PendingIntents distinct.
     */
    const val REQUEST_SLOT: Int = 40

    const val REQUEST_SHOW: Int = 41
}
