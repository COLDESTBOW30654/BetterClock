package de.jeanlucmakiola.clockula.interop

/**
 * The **internal** transport from the exported door to `MainActivity`. The
 * platform's own action strings never reach the shell — the door translates
 * them — so a process death that recreates `MainActivity` with its original
 * intent replays navigation and never a write (M9 D1).
 */
object InteropIntents {
    private const val PREFIX = "de.jeanlucmakiola.clockula."

    const val ACTION_OPEN_ALARM_EDITOR: String = PREFIX + "action.OPEN_ALARM_EDITOR"
    const val ACTION_COMPOSE_TIMER: String = PREFIX + "action.COMPOSE_TIMER"
    const val ACTION_CHOOSE_ALARM_TO_DISMISS: String = PREFIX + "action.CHOOSE_ALARM_TO_DISMISS"

    const val EXTRA_ALARM_ID: String = PREFIX + "extra.INTEROP_ALARM_ID"
    const val EXTRA_ALARM_IDS: String = PREFIX + "extra.INTEROP_ALARM_IDS"

    /** All three, for the distinctness assertions. */
    val ACTIONS: List<String> = listOf(
        ACTION_OPEN_ALARM_EDITOR,
        ACTION_COMPOSE_TIMER,
        ACTION_CHOOSE_ALARM_TO_DISMISS,
    )
}
