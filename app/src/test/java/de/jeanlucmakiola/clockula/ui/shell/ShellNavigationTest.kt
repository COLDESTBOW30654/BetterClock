package de.jeanlucmakiola.clockula.ui.shell

import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.stopwatch.StopwatchIntents
import de.jeanlucmakiola.clockula.timer.TimerIntents
import de.jeanlucmakiola.clockula.ui.alarms.AlarmRoutes
import de.jeanlucmakiola.clockula.ui.settings.SettingsRoutes
import de.jeanlucmakiola.clockula.ui.timers.TimerRoutes
import org.junit.jupiter.api.Test

/**
 * The shell's navigation policy as pure data: which tab is the root, what a tab
 * tap does to the back stack and the pager, and where Back goes. The lines that
 * replay a [TabSelection] onto a `NavController` and a `PagerState` are not
 * worth testing; this is.
 */
class ShellNavigationTest {

    @Test
    fun `the five tabs are listed in tab order`() {
        val tabs = ShellNavigation.topLevel

        assertThat(tabs).containsExactly(
            ClockulaDestination.ALARMS,
            ClockulaDestination.TIMERS,
            ClockulaDestination.STOPWATCH,
            ClockulaDestination.WORLD_CLOCK,
            ClockulaDestination.SETTINGS,
        ).inOrder()
    }

    @Test
    fun `every tab has its own non-blank page key`() {
        val keys = ShellNavigation.topLevel.map { it.key }

        assertThat(keys.filter { it.isNotBlank() }.toSet()).hasSize(5)
    }

    @Test
    fun `every tab has its own title resource`() {
        val titles = ShellNavigation.topLevel.map { it.titleRes }

        assertThat(titles.filter { it != 0 }.toSet()).hasSize(5)
    }

    @Test
    fun `alarms is the start destination`() {
        assertThat(ShellNavigation.start).isEqualTo(ClockulaDestination.ALARMS)
    }

    // --- #2: the tabs are pages of one pager ---

    @Test
    fun `each tab's own page resolves back to it`() {
        val resolved = ClockulaDestination.entries.map {
            ShellNavigation.destinationAt(ShellNavigation.pageOf(it))
        }

        assertThat(resolved).isEqualTo(ClockulaDestination.entries.toList())
    }

    @Test
    fun `pages follow tab order`() {
        val pages = ShellNavigation.topLevel.map(ShellNavigation::pageOf)

        assertThat(pages).containsExactly(0, 1, 2, 3, 4).inOrder()
    }

    @Test
    fun `an out-of-range page clamps instead of throwing`() {
        assertThat(ShellNavigation.destinationAt(-1)).isEqualTo(ClockulaDestination.ALARMS)
        assertThat(ShellNavigation.destinationAt(9)).isEqualTo(ClockulaDestination.SETTINGS)
    }

    @Test
    fun `the tabs route and an unknown host are not nested`() {
        assertThat(ShellNavigation.isNested(ShellNavigation.TABS_ROUTE)).isFalse()
        assertThat(ShellNavigation.isNested(null)).isFalse()
    }

    @Test
    fun `editors, the timer setup page and settings sub-screens are nested over the tabs`() {
        val routes = listOf(
            AlarmRoutes.EDITOR_PATTERN,
            TimerRoutes.EDITOR_PATTERN,
            TimerRoutes.NEW,
            SettingsRoutes.SELF_CHECK,
            SettingsRoutes.BACKUP,
            SettingsRoutes.BEDTIME,
            SettingsRoutes.CHANGELOG,
            SettingsRoutes.LICENSE,
            SettingsRoutes.PRIVACY,
        )

        assertThat(routes.map(ShellNavigation::isNested).toSet()).containsExactly(true)
    }

    @Test
    fun `a tap on the tabs slides there without touching the back stack`() {
        val selection = ShellNavigation.onTabSelected(ShellNavigation.TABS_ROUTE, ClockulaDestination.TIMERS)

        assertThat(selection).isEqualTo(
            TabSelection(ClockulaDestination.TIMERS, popToTabs = false, animate = true),
        )
    }

    @Test
    fun `a tap over a nested screen pops back to the tabs and jumps`() {
        val selection = ShellNavigation.onTabSelected(SettingsRoutes.SELF_CHECK, ClockulaDestination.STOPWATCH)

        assertThat(selection).isEqualTo(
            TabSelection(ClockulaDestination.STOPWATCH, popToTabs = true, animate = false),
        )
    }

    @Test
    fun `re-selecting the tab under its editor pops the editor`() {
        val selection = ShellNavigation.onTabSelected(TimerRoutes.EDITOR_PATTERN, ClockulaDestination.TIMERS)

        assertThat(selection.popToTabs).isTrue()
        assertThat(selection.destination).isEqualTo(ClockulaDestination.TIMERS)
    }

    @Test
    fun `a tab asked for by an intent never slides, wherever the app was`() {
        val routes = listOf(null, ShellNavigation.TABS_ROUTE, AlarmRoutes.EDITOR_PATTERN, SettingsRoutes.BACKUP)

        val animated = routes.map { ShellNavigation.onTabRequested(it, ClockulaDestination.WORLD_CLOCK).animate }

        assertThat(animated.toSet()).containsExactly(false)
    }

    @Test
    fun `a tab asked for by an intent pops any nested screen, so it lands on the tab itself`() {
        val selection = ShellNavigation.onTabRequested(SettingsRoutes.SELF_CHECK, ClockulaDestination.ALARMS)

        assertThat(selection).isEqualTo(
            TabSelection(ClockulaDestination.ALARMS, popToTabs = true, animate = false),
        )
    }

    @Test
    fun `swiping pages the tabs under a navigation bar`() {
        val bars = listOf(
            NavigationSuiteType.ShortNavigationBarCompact,
            NavigationSuiteType.ShortNavigationBarMedium,
            NavigationSuiteType.NavigationBar,
        )

        assertThat(bars.map(ShellNavigation::swipesBetweenTabs).toSet()).containsExactly(true)
    }

    @Test
    fun `swiping is off beside a rail, a drawer, or no navigation at all`() {
        val others = listOf(
            NavigationSuiteType.WideNavigationRailCollapsed,
            NavigationSuiteType.WideNavigationRailExpanded,
            NavigationSuiteType.NavigationRail,
            NavigationSuiteType.NavigationDrawer,
            NavigationSuiteType.None,
        )

        assertThat(others.map(ShellNavigation::swipesBetweenTabs).toSet()).containsExactly(false)
    }

    // --- back ---

    @Test
    fun `back from alarms leaves the app`() {
        assertThat(ShellNavigation.onBack(ShellNavigation.TABS_ROUTE, ClockulaDestination.ALARMS))
            .isEqualTo(ShellBackAction.Exit)
    }

    @Test
    fun `back from any other tab returns to alarms`() {
        val actions = listOf(
            ClockulaDestination.TIMERS,
            ClockulaDestination.STOPWATCH,
            ClockulaDestination.WORLD_CLOCK,
            ClockulaDestination.SETTINGS,
        ).map { ShellNavigation.onBack(ShellNavigation.TABS_ROUTE, it) }

        assertThat(actions.toSet()).containsExactly(ShellBackAction.GoTo(ClockulaDestination.ALARMS))
    }

    @Test
    fun `back before the first destination is known leaves the app`() {
        assertThat(ShellNavigation.onBack(null, ClockulaDestination.TIMERS)).isEqualTo(ShellBackAction.Exit)
    }

    @Test
    fun `back from a nested screen is not the shell's to intercept, whatever tab is under it`() {
        val actions = ClockulaDestination.entries.map { ShellNavigation.onBack(SettingsRoutes.SELF_CHECK, it) }

        assertThat(actions.toSet()).containsExactly(ShellBackAction.Exit)
    }

    // --- M6 §5.15: the timer editor's route, and the notification's deep link ---

    /** §5.15 #2 */
    @Test
    fun `the shell stands aside on back, leaving the timer editor to pop itself`() {
        assertThat(ShellNavigation.onBack(TimerRoutes.EDITOR_PATTERN, ClockulaDestination.TIMERS))
            .isEqualTo(ShellBackAction.Exit)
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

    // --- #8: a widget picks the tab it opens ---

    @Test
    fun `every tab's show action asks for that tab`() {
        val resolved = ClockulaDestination.entries.map {
            ShellNavigation.tabForAction(ShellNavigation.showActionOf(it))
        }

        assertThat(resolved).isEqualTo(ClockulaDestination.entries.toList())
    }

    @Test
    fun `every tab's show action opens it as a plain tab request`() {
        val requests = ClockulaDestination.entries.map {
            ShellNavigation.requestFor(ShellNavigation.showActionOf(it), null, emptyList())
        }

        assertThat(requests).isEqualTo(ClockulaDestination.entries.map(ShellRequest::OpenTab))
    }
}
