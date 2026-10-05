package de.jeanlucmakiola.clockula.ui.alarms

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.ui.shell.ClockulaDestination
import de.jeanlucmakiola.clockula.ui.shell.ShellBackAction
import de.jeanlucmakiola.clockula.ui.shell.ShellNavigation
import org.junit.jupiter.api.Test

/**
 * The editor is a sibling route in the same flat `NavHost`, so M4's navigation
 * policy already answers what the tab bar shows and who owns back (M5 D1).
 */
class AlarmRoutesTest {

    @Test
    fun `the editor route carries the alarm's id`() {
        assertThat(AlarmRoutes.editor(7L)).isEqualTo("alarms/edit/7")
        assertThat(AlarmRoutes.newEditor(7L)).isEqualTo("alarms/edit/7?pickTime=true")
    }

    @Test
    fun `the pattern's placeholder is the declared argument name`() {
        assertThat(AlarmRoutes.EDITOR_PATTERN).contains("{" + AlarmRoutes.ARG_ALARM_ID + "}")
    }

    @Test
    fun `the editor is a screen nested over the tabs`() {
        assertThat(ShellNavigation.isNested(AlarmRoutes.EDITOR_PATTERN)).isTrue()
    }

    @Test
    fun `the shell stands aside on back, leaving the editor to pop itself`() {
        assertThat(ShellNavigation.onBack(AlarmRoutes.EDITOR_PATTERN, ClockulaDestination.ALARMS))
            .isEqualTo(ShellBackAction.Exit)
    }
}
