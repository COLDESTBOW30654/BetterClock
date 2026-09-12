package de.jeanlucmakiola.clockula.ui.timers

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * §5.16 — 3 cases. The editor is a sibling route in the same flat `NavHost`, so
 * M4's navigation policy already answers what the tab bar shows and who owns
 * back; those two properties are §5.15's.
 */
class TimerRoutesTest {

    /** §5.16 #1 */
    @Test
    fun `the editor route carries the timer's id`() {
        assertThat(TimerRoutes.editor(7L)).isEqualTo("timers/edit/7")
    }

    /** §5.16 #2 */
    @Test
    fun `the pattern's placeholder is the declared argument name`() {
        assertThat(TimerRoutes.EDITOR_PATTERN).contains("{" + TimerRoutes.ARG_TIMER_ID + "}")
    }

    /** §5.16 #3 */
    @Test
    fun `a negative id is a route, not a crash`() {
        val prefix = TimerRoutes.EDITOR_PATTERN.substringBefore("{")

        assertThat(TimerRoutes.editor(-1L)).isEqualTo(prefix + "-1")
    }
}
