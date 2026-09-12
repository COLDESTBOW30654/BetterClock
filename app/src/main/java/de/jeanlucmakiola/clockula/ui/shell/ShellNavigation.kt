package de.jeanlucmakiola.clockula.ui.shell

/** What a tab tap does to the back stack. Pure data; the composable replays it. */
data class TabNavCommand(
    val route: String,
    val popUpTo: String,
    val popUpToInclusive: Boolean,
    val saveState: Boolean,
    val restoreState: Boolean,
    val launchSingleTop: Boolean,
)

sealed interface ShellBackAction {
    data class GoTo(val destination: ClockulaDestination) : ShellBackAction

    /** Not ours — let the dispatcher continue, which leaves the app. */
    data object Exit : ShellBackAction
}

/** The shell's navigation policy, as pure functions over routes. */
object ShellNavigation {

    val start: ClockulaDestination = ClockulaDestination.ALARMS

    val topLevel: List<ClockulaDestination> = ClockulaDestination.entries.toList()

    private val byRoute: Map<String, ClockulaDestination> = topLevel.associateBy { it.route }

    /** Exact match only: a nested route is not a tab. */
    fun destinationOf(route: String?): ClockulaDestination? = byRoute[route]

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
     * Alarms is the shell's root: back from any other tab returns to it, and
     * back from Alarms leaves the app. An unrecognised route is a nested
     * destination the `NavController` pops itself, so the shell stands aside.
     */
    fun onBack(currentRoute: String?): ShellBackAction = when (destinationOf(currentRoute)) {
        null, start -> ShellBackAction.Exit
        else -> ShellBackAction.GoTo(start)
    }
}
