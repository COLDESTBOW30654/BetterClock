package de.jeanlucmakiola.clockula.ui.widget

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.widget.ClockWidgetTapTarget
import de.jeanlucmakiola.clockula.domain.widget.parseClockWidgetTapTarget
import de.jeanlucmakiola.clockula.ui.shell.ClockulaDestination
import de.jeanlucmakiola.clockula.ui.shell.ShellNavigation
import org.junit.jupiter.api.Test

/**
 * A clock widget's tap (#8) reaches `MainActivity` as an action, and the shell
 * maps that action back to a tab: the round trip has to come out on the tab
 * the user picked, for every one of them.
 */
class ClockTapTargetTest {

    @Test
    fun `every tap target is one of the four clock tabs of the same name, in order`() {
        val destinations = ClockWidgetTapTarget.entries.map { it.destination }

        assertThat(destinations).containsExactly(
            ClockulaDestination.ALARMS,
            ClockulaDestination.TIMERS,
            ClockulaDestination.STOPWATCH,
            ClockulaDestination.WORLD_CLOCK,
        ).inOrder()
        ClockWidgetTapTarget.entries.forEach { assertThat(it.destination.name).isEqualTo(it.name) }
    }

    @Test
    fun `every tap target's action opens its own tab`() {
        ClockWidgetTapTarget.entries.forEach { target ->
            val action = ShellNavigation.showActionOf(target.destination)

            assertThat(ShellNavigation.tabForAction(action)).isEqualTo(target.destination)
        }
    }

    @Test
    fun `a widget with no stored tap target opens alarms`() {
        assertThat(parseClockWidgetTapTarget(null).destination).isEqualTo(ClockulaDestination.ALARMS)
    }
}
