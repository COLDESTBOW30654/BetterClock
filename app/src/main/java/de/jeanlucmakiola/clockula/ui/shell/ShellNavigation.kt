package de.jeanlucmakiola.clockula.ui.shell

import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import de.jeanlucmakiola.clockula.interop.InteropIntents
import de.jeanlucmakiola.clockula.stopwatch.StopwatchIntents
import de.jeanlucmakiola.clockula.timer.TimerIntents
import de.jeanlucmakiola.clockula.ui.alarms.AlarmRoutes
import de.jeanlucmakiola.clockula.ui.timers.TimerRoutes

/** What a tab tap does to the back stack. Pure data; the composable replays it. */
data class TabNavCommand(
    val route: String,
    val popUpTo: String,
    val popUpToInclusive: Boolean,
    val saveState: Boolean,
    val restoreState: Boolean,
    val launchSingleTop: Boolean,
)

/**
 * What an incoming intent asks the shell to do. Three of the `AlarmClock`
 * contract's outcomes are not "select a tab" (M9 D23).
 */
sealed interface ShellRequest {
    data class OpenTab(val destination: ClockulaDestination) : ShellRequest
    data class OpenAlarmEditor(val alarmId: Long) : ShellRequest
    data object ComposeTimer : ShellRequest
    data class ChooseAlarmToDismiss(val alarmIds: List<Long>) : ShellRequest
}

sealed interface ShellBackAction {
    data class GoTo(val destination: ClockulaDestination) : ShellBackAction

    /** Not ours — let the dispatcher continue, which leaves the app. */
    data object Exit : ShellBackAction
}

/** The shell's navigation policy, as pure functions over routes. */
object ShellNavigation {

    /**
     * Internal only, like [de.jeanlucmakiola.clockula.interop.InteropIntents]'
     * actions: nothing outside the app sends this. It exists because the clock
     * widget (M10) needs to open the World clock tab the same way a
     * notification opens its tab, and no `AlarmClock`-contract action covers a
     * world clock.
     */
    const val ACTION_SHOW_WORLD_CLOCK: String = "de.jeanlucmakiola.clockula.action.SHOW_WORLD_CLOCK"

    val start: ClockulaDestination = ClockulaDestination.ALARMS

    val topLevel: List<ClockulaDestination> = ClockulaDestination.entries.toList()

    private val byRoute: Map<String, ClockulaDestination> = topLevel.associateBy { it.route }

    /** Exact match only: a nested route is not a tab. */
    fun destinationOf(route: String?): ClockulaDestination? = byRoute[route]

    /**
     * Keep the parent tab highlighted while its editor — or setup page — is open.
     *
     * Settings (M10) deliberately has **no** entry here: it opens from a gear on
     * every tab, not from one owning tab, so there is no single parent to
     * highlight. It falls through to [destinationOf], which returns null for it,
     * and the caller's `selected ?: start` then leaves Alarms highlighted
     * underneath — the same fallback an unrecognised route already gets.
     */
    fun selectedDestinationOf(route: String?): ClockulaDestination? = when (route) {
        AlarmRoutes.EDITOR_PATTERN -> ClockulaDestination.ALARMS
        TimerRoutes.EDITOR_PATTERN, TimerRoutes.NEW -> ClockulaDestination.TIMERS
        else -> destinationOf(route)
    }

    /**
     * The canonical multi-back-stack command. Re-selecting the tab the user is
     * already on does *not* restore its saved stack, which pops that tab back
     * to its own root — the standard behaviour, and the contract M5's editor
     * will rely on.
     */
    fun onTabSelected(currentRoute: String?, target: ClockulaDestination): TabNavCommand =
        TabNavCommand(
            route = target.route,
            popUpTo = start.route,
            popUpToInclusive = false,
            saveState = true,
            restoreState = currentRoute != target.route,
            launchSingleTop = true,
        )

    /**
     * The tab an incoming intent action asks for. Null for null and for
     * anything unknown, so an unrecognised action leaves the start destination
     * alone (M6 D24). M9 finished it with one more action: the platform's own
     * `AlarmClock` strings never reach `MainActivity` — the exported door
     * translates them into these internal ones — so mapping them here would be
     * dead code that looks like a contract (M9 D22).
     */
    fun tabForAction(action: String?): ClockulaDestination? = when (action) {
        AlarmIntents.ACTION_SHOW_ALARMS -> ClockulaDestination.ALARMS
        TimerIntents.ACTION_SHOW_TIMERS -> ClockulaDestination.TIMERS
        StopwatchIntents.ACTION_SHOW_STOPWATCH -> ClockulaDestination.STOPWATCH
        ACTION_SHOW_WORLD_CLOCK -> ClockulaDestination.WORLD_CLOCK
        else -> null
    }

    /**
     * The request an incoming *internal* intent makes of the shell. Null for an
     * action the shell does not answer; **degrades rather than throws** — a
     * missing or non-positive alarm id, or an empty id list, falls back to the
     * Alarms tab (M9 D23).
     */
    fun requestFor(action: String?, alarmId: Long?, alarmIds: List<Long>): ShellRequest? =
        when (action) {
            null -> null
            InteropIntents.ACTION_OPEN_ALARM_EDITOR ->
                if (alarmId != null && alarmId > 0L) {
                    ShellRequest.OpenAlarmEditor(alarmId)
                } else {
                    ShellRequest.OpenTab(ClockulaDestination.ALARMS)
                }
            InteropIntents.ACTION_COMPOSE_TIMER -> ShellRequest.ComposeTimer
            InteropIntents.ACTION_CHOOSE_ALARM_TO_DISMISS ->
                if (alarmIds.isEmpty()) {
                    ShellRequest.OpenTab(ClockulaDestination.ALARMS)
                } else {
                    ShellRequest.ChooseAlarmToDismiss(alarmIds)
                }
            // An unknown action is never rescued by its extras.
            else -> tabForAction(action)?.let(ShellRequest::OpenTab)
        }

    /**
     * Alarms is the shell's root: back from any other tab returns to it, and
     * back from Alarms leaves the app. An unrecognised route is a nested
     * destination the `NavController` pops itself, so the shell stands aside.
     */
    fun onBack(currentRoute: String?): ShellBackAction = when (destinationOf(currentRoute)) {
        null, start -> ShellBackAction.Exit
        else -> ShellBackAction.GoTo(start)
    }
}
