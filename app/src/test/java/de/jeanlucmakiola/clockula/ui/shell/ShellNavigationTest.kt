package de.jeanlucmakiola.clockula.ui.shell

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.stopwatch.StopwatchIntents
import de.jeanlucmakiola.clockula.timer.TimerIntents
import de.jeanlucmakiola.clockula.ui.alarms.AlarmRoutes
import de.jeanlucmakiola.clockula.ui.settings.SettingsRoutes
import de.jeanlucmakiola.clockula.ui.timers.TimerRoutes
import org.junit.jupiter.api.Test

/**
 * The shell's navigation policy as pure data: which tab is the root, what a tab
 * tap does to the back stack, and where Back goes. The four lines that replay a
 * [TabNavCommand] onto a `NavController` are not worth testing; this is.
 */
class ShellNavigationTest {

    @Test
    fun `the four tabs are listed in tab order`() {
        val tabs = ShellNavigation.topLevel

        assertThat(tabs).containsExactly(
            ClockulaDestination.ALARMS,
            ClockulaDestination.TIMERS,
            ClockulaDestination.STOPWATCH,
            ClockulaDestination.WORLD_CLOCK,
        ).inOrder()
    }

    @Test
    fun `every tab has its own non-blank route`() {
        val routes = ShellNavigation.topLevel.map { it.route }

        assertThat(routes.filter { it.isNotBlank() }.toSet()).hasSize(4)
    }

    @Test
    fun `every tab has its own title resource`() {
        val titles = ShellNavigation.topLevel.map { it.titleRes }

        assertThat(titles.filter { it != 0 }.toSet()).hasSize(4)
    }

    @Test
    fun `alarms is the start destination`() {
        assertThat(ShellNavigation.start).isEqualTo(ClockulaDestination.ALARMS)
    }

    @Test
    fun `each tab's own route resolves back to it`() {
        val resolved = ClockulaDestination.entries.map { ShellNavigation.destinationOf(it.route) }

        assertThat(resolved).isEqualTo(ClockulaDestination.entries.toList())
    }

    @Test
    fun `a null route resolves to no destination`() {
        assertThat(ShellNavigation.destinationOf(null)).isNull()
    }

    @Test
    fun `an unknown route resolves to no destination`() {
        assertThat(ShellNavigation.destinationOf("nope")).isNull()
    }

    @Test
    fun `a nested route does not resolve by prefix`() {
        assertThat(ShellNavigation.destinationOf("alarms/12")).isNull()
    }

    @Test
    fun `selecting another tab saves and restores the tab's own stack`() {
        val command = ShellNavigation.onTabSelected("alarms", ClockulaDestination.TIMERS)

        assertThat(command).isEqualTo(
            TabNavCommand(
                route = "timers",
                popUpTo = "alarms",
                popUpToInclusive = false,
                saveState = true,
                restoreState = true,
                launchSingleTop = true,
            ),
        )
    }

    @Test
    fun `re-selecting the current tab pops its own stack instead of restoring it`() {
        val command = ShellNavigation.onTabSelected("timers", ClockulaDestination.TIMERS)

        assertThat(command).isEqualTo(
            TabNavCommand(
                route = "timers",
                popUpTo = "alarms",
                popUpToInclusive = false,
                saveState = true,
                restoreState = false,
                launchSingleTop = true,
            ),
        )
    }

    @Test
    fun `selecting a tab before the first destination is known restores its stack`() {
        val command = ShellNavigation.onTabSelected(null, ClockulaDestination.TIMERS)

        assertThat(command.restoreState).isTrue()
    }

    @Test
    fun `every tab tap pops up to the start destination`() {
        val popUpTos = ClockulaDestination.entries.flatMap { current ->
            ClockulaDestination.entries.map { target ->
                ShellNavigation.onTabSelected(current.route, target).popUpTo
            }
        }

        assertThat(popUpTos.toSet()).containsExactly(ShellNavigation.start.route)
    }

    @Test
    fun `back from alarms leaves the app`() {
        assertThat(ShellNavigation.onBack("alarms")).isEqualTo(ShellBackAction.Exit)
    }

    @Test
    fun `back from any other tab returns to alarms`() {
        val actions = listOf("timers", "stopwatch", "world_clock").map(ShellNavigation::onBack)

        assertThat(actions).containsExactly(
            ShellBackAction.GoTo(ClockulaDestination.ALARMS),
            ShellBackAction.GoTo(ClockulaDestination.ALARMS),
            ShellBackAction.GoTo(ClockulaDestination.ALARMS),
        )
    }

    @Test
    fun `back before the first destination is known leaves the app`() {
        assertThat(ShellNavigation.onBack(null)).isEqualTo(ShellBackAction.Exit)
    }

    @Test
    fun `back from a nested destination is not the shell's to intercept`() {
        assertThat(ShellNavigation.onBack("alarms/12")).isEqualTo(ShellBackAction.Exit)
    }

    // --- M6 §5.15: the timer editor's route, and the notification's deep link ---

    /** §5.15 #1 */
    @Test
    fun `the timer editor is no tab, so the timers tab stays selected`() {
        assertThat(ShellNavigation.destinationOf(TimerRoutes.editor(7L))).isNull()
    }

    // --- M10: settings has no single owning tab ---

    @Test
    fun `settings has no owning tab, so the caller falls back to the start destination`() {
        assertThat(ShellNavigation.selectedDestinationOf(SettingsRoutes.MAIN)).isNull()
        assertThat(ShellNavigation.selectedDestinationOf(SettingsRoutes.SELF_CHECK)).isNull()
        assertThat(ShellNavigation.selectedDestinationOf(SettingsRoutes.BACKUP)).isNull()
    }

    @Test
    fun `editors highlight their parent tab`() {
        assertThat(ShellNavigation.selectedDestinationOf(AlarmRoutes.EDITOR_PATTERN))
            .isEqualTo(ClockulaDestination.ALARMS)
        assertThat(ShellNavigation.selectedDestinationOf(TimerRoutes.EDITOR_PATTERN))
            .isEqualTo(ClockulaDestination.TIMERS)
    }

    /** §5.15 #2 */
    @Test
    fun `the shell stands aside on back, leaving the timer editor to pop itself`() {
        assertThat(ShellNavigation.onBack(TimerRoutes.editor(7L))).isEqualTo(ShellBackAction.Exit)
    }

    /** §5.15 #3 */
    @Test
    fun `a timer notification asks for the timers tab`() {
        assertThat(ShellNavigation.tabForAction(TimerIntents.ACTION_SHOW_TIMERS))
            .isEqualTo(ClockulaDestination.TIMERS)
    }

    /** §5.15 #4 */
    @Test
    fun `an absent or unknown action asks for no tab at all`() {
        val answers = listOf(
            ShellNavigation.tabForAction(null),
            ShellNavigation.tabForAction("android.intent.action.MAIN"),
        )

        assertThat(answers).containsExactly(null, null)
    }

    // --- M7 §5.11: the stopwatch notification's deep link (D16) ---

    /** §5.11 #1 */
    @Test
    fun `a stopwatch notification asks for the stopwatch tab`() {
        assertThat(ShellNavigation.tabForAction(StopwatchIntents.ACTION_SHOW_STOPWATCH))
            .isEqualTo(ClockulaDestination.STOPWATCH)
    }

    /** §5.11 #2 */
    @Test
    fun `the third action changes none of the other answers`() {
        val answers = listOf(
            ShellNavigation.tabForAction(TimerIntents.ACTION_SHOW_TIMERS),
            ShellNavigation.tabForAction(null),
            ShellNavigation.tabForAction("android.intent.action.VIEW"),
        )

        assertThat(answers).containsExactly(ClockulaDestination.TIMERS, null, null).inOrder()
    }
}
