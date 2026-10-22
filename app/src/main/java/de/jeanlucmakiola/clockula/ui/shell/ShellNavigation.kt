package de.jeanlucmakiola.clockula.ui.shell

import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import de.jeanlucmakiola.clockula.bedtime.BedtimeIntents
import de.jeanlucmakiola.clockula.interop.InteropIntents
import de.jeanlucmakiola.clockula.stopwatch.StopwatchIntents
import de.jeanlucmakiola.clockula.timer.TimerIntents

/**
 * What selecting a tab does. Pure data; the shell replays it onto the
 * `NavController` and the pager.
 */
data class TabSelection(
    val destination: ClockulaDestination,
    /** Pop whatever is open over the tabs — an editor, Settings — back to them first. */
    val popToTabs: Boolean,
    /**
     * Slide the pager there. False jumps instead: over a nested screen the
     * `NavHost`'s own fade carries the change, and a slide would play unseen
     * underneath it.
     */
    val animate: Boolean,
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

    /** The bedtime screen, from its reminder or from the mode's page in Settings (issue #1). */
    data object OpenBedtime : ShellRequest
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
     * widgets (M10) need to open the World clock tab the same way a
     * notification opens its tab, and no `AlarmClock`-contract action covers a
     * world clock. Since #8 that is one of four tabs a clock widget can open,
     * and Alarms is the default.
     */
    const val ACTION_SHOW_WORLD_CLOCK: String = "de.jeanlucmakiola.clockula.action.SHOW_WORLD_CLOCK"

    /**
     * The one `NavHost` route the four tabs share: a pager holds them, and the
     * pager — not the back stack — says which one is showing. Everything else in
     * the host (the editors, the timer setup page, Settings) is a nested screen
     * pushed over it.
     */
    const val TABS_ROUTE: String = "tabs"

    val start: ClockulaDestination = ClockulaDestination.ALARMS

    val topLevel: List<ClockulaDestination> = ClockulaDestination.entries.toList()

    /** The tab on pager page [page]; out of range clamps rather than throws. */
    fun destinationAt(page: Int): ClockulaDestination = topLevel[page.coerceIn(0, topLevel.lastIndex)]

    /** The pager page [destination] lives on. */
    fun pageOf(destination: ClockulaDestination): Int = topLevel.indexOf(destination)

    /**
     * Whether [route] is a screen pushed over the tabs. Null — before the host
     * has its first destination — is not: there is nothing to pop yet.
     */
    fun isNested(route: String?): Boolean = route != null && route != TABS_ROUTE

    /**
     * A tab tap. Over a nested screen it pops back to the tabs first, so
     * re-selecting the tab underneath an editor closes the editor — the
     * standard behaviour, and the contract M5's editor relies on. Every nested
     * screen writes as the user goes (M5 D22), so popping one loses nothing.
     */
    fun onTabSelected(currentRoute: String?, target: ClockulaDestination): TabSelection {
        val nested = isNested(currentRoute)
        return TabSelection(target, popToTabs = nested, animate = !nested)
    }

    /**
     * A tab an intent asks for — a notification, a widget, the exported door.
     * The same pop as a tap, so it lands on the tab itself whatever was open,
     * but a jump rather than a slide: the user did not come from the
     * neighbouring tab, they came from outside the app.
     */
    fun onTabRequested(currentRoute: String?, target: ClockulaDestination): TabSelection =
        onTabSelected(currentRoute, target).copy(animate = false)

    /**
     * Whether a horizontal swipe pages between the tabs, given the navigation
     * component the window gets.
     *
     * Only under a navigation **bar**. A bar is a horizontal row of the same
     * four tabs, so a sideways swipe maps onto it one to one. A rail stacks them
     * vertically down the side of a tablet or an unfolded foldable, where a
     * sideways swipe has no counterpart in the navigation the user can see —
     * and a wide window's content is where a horizontal gesture is most likely
     * meant for the content itself. There, tabs change by tapping the rail.
     */
    fun swipesBetweenTabs(type: NavigationSuiteType): Boolean =
        type == NavigationSuiteType.ShortNavigationBarCompact ||
            type == NavigationSuiteType.ShortNavigationBarMedium ||
            type == NavigationSuiteType.NavigationBar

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
     * The internal action that opens [destination] — [tabForAction]'s inverse,
     * for a surface that lets the user pick the tab (the clock widgets, #8).
     */
    fun showActionOf(destination: ClockulaDestination): String = when (destination) {
        ClockulaDestination.ALARMS -> AlarmIntents.ACTION_SHOW_ALARMS
        ClockulaDestination.TIMERS -> TimerIntents.ACTION_SHOW_TIMERS
        ClockulaDestination.STOPWATCH -> StopwatchIntents.ACTION_SHOW_STOPWATCH
        ClockulaDestination.WORLD_CLOCK -> ACTION_SHOW_WORLD_CLOCK
    }

    /**
     * The request an incoming *internal* intent makes of the shell. Null for an
     * action the shell does not answer; **degrades rather than throws** — a
     * missing or non-positive alarm id, or an empty id list, falls back to the
     * Alarms tab (M9 D23).
     */
    fun requestFor(
        action: String?,
        alarmId: Long?,
        alarmIds: List<Long>,
        forZenRule: Boolean = false,
    ): ShellRequest? =
        when (action) {
            // Settings opening the bedtime rule's configuration activity: an
            // explicit component, a rule id extra, and no action (issue #1).
            null -> if (forZenRule) ShellRequest.OpenBedtime else null
            InteropIntents.ACTION_OPEN_ALARM_EDITOR ->
                if (alarmId != null && alarmId > 0L) {
                    ShellRequest.OpenAlarmEditor(alarmId)
                } else {
                    ShellRequest.OpenTab(ClockulaDestination.ALARMS)
                }
            InteropIntents.ACTION_COMPOSE_TIMER -> ShellRequest.ComposeTimer
            BedtimeIntents.ACTION_SHOW_BEDTIME -> ShellRequest.OpenBedtime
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
     * back from Alarms leaves the app. A nested screen is the `NavController`'s
     * to pop, and a null route has nothing under it, so the shell stands aside.
     */
    fun onBack(currentRoute: String?, current: ClockulaDestination): ShellBackAction =
        if (currentRoute != TABS_ROUTE || current == start) {
            ShellBackAction.Exit
        } else {
            ShellBackAction.GoTo(start)
        }
}
