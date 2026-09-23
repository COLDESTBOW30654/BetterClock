package de.jeanlucmakiola.clockula.interop

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import de.jeanlucmakiola.clockula.domain.interop.InteropOutcome
import de.jeanlucmakiola.clockula.domain.interop.InteropSurface
import de.jeanlucmakiola.clockula.timer.TimerIntents
import de.jeanlucmakiola.clockula.ui.shell.ClockulaDestination
import de.jeanlucmakiola.clockula.ui.shell.ShellNavigation
import de.jeanlucmakiola.clockula.ui.shell.ShellRequest
import org.junit.jupiter.api.Test

/**
 * The pure half of the launch: which internal action an outcome asks for. The
 * round trip is the point — what the door decided is what the shell replays,
 * with no third spelling of the same answer in between.
 */
class InteropLaunchTest {

    @Test
    fun `showing alarms asks for the internal alarms action`() {
        assertThat(InteropLaunch.actionFor(InteropOutcome.Show(InteropSurface.ALARMS)))
            .isEqualTo(AlarmIntents.ACTION_SHOW_ALARMS)
    }

    @Test
    fun `showing timers asks for the internal timers action`() {
        assertThat(InteropLaunch.actionFor(InteropOutcome.Show(InteropSurface.TIMERS)))
            .isEqualTo(TimerIntents.ACTION_SHOW_TIMERS)
    }

    @Test
    fun `an editor outcome asks for the editor action`() {
        assertThat(InteropLaunch.actionFor(InteropOutcome.OpenAlarmEditor(7L)))
            .isEqualTo(InteropIntents.ACTION_OPEN_ALARM_EDITOR)
    }

    @Test
    fun `a compose-timer outcome asks for the compose action`() {
        assertThat(InteropLaunch.actionFor(InteropOutcome.ComposeTimer))
            .isEqualTo(InteropIntents.ACTION_COMPOSE_TIMER)
    }

    @Test
    fun `a chooser outcome asks for the chooser action`() {
        assertThat(InteropLaunch.actionFor(InteropOutcome.ChooseAlarmToDismiss(listOf(1L, 2L))))
            .isEqualTo(InteropIntents.ACTION_CHOOSE_ALARM_TO_DISMISS)
    }

    @Test
    fun `a done outcome launches nothing at all`() {
        assertThat(InteropLaunch.actionFor(InteropOutcome.Done)).isNull()
    }

    @Test
    fun `every outcome that shows something round-trips into the request it meant`() {
        val expected = listOf(
            InteropOutcome.Show(InteropSurface.ALARMS) to
                ShellRequest.OpenTab(ClockulaDestination.ALARMS),
            InteropOutcome.Show(InteropSurface.TIMERS) to
                ShellRequest.OpenTab(ClockulaDestination.TIMERS),
            InteropOutcome.OpenAlarmEditor(7L) to ShellRequest.OpenAlarmEditor(7L),
            InteropOutcome.ComposeTimer to ShellRequest.ComposeTimer,
            InteropOutcome.ChooseAlarmToDismiss(listOf(3L, 1L)) to
                ShellRequest.ChooseAlarmToDismiss(listOf(3L, 1L)),
        )

        val replayed = expected.map { (outcome, _) ->
            ShellNavigation.requestFor(
                action = InteropLaunch.actionFor(outcome),
                alarmId = (outcome as? InteropOutcome.OpenAlarmEditor)?.alarmId,
                alarmIds = (outcome as? InteropOutcome.ChooseAlarmToDismiss)?.alarmIds ?: emptyList(),
            )
        }

        assertThat(replayed).isEqualTo(expected.map { it.second })
    }
}
