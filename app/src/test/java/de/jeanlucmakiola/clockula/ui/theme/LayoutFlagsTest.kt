package de.jeanlucmakiola.clockula.ui.theme

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.floret.prefs.ActionStyle
import de.jeanlucmakiola.floret.prefs.Appearance
import de.jeanlucmakiola.floret.prefs.LayoutDensity
import org.junit.jupiter.api.Test

class LayoutFlagsTest {

    @Test
    fun `the defaults turn nothing on`() {
        assertThat(Appearance().layoutFlags()).isEqualTo(LayoutFlags(false, false, false))
    }

    @Test
    fun `each choice turns on its own flag and no other`() {
        assertThat(Appearance(density = LayoutDensity.COMPACT).layoutFlags())
            .isEqualTo(LayoutFlags(compactLayout = true, shapedActions = false, reduceMotion = false))
        assertThat(Appearance(actionStyle = ActionStyle.SHAPES).layoutFlags())
            .isEqualTo(LayoutFlags(compactLayout = false, shapedActions = true, reduceMotion = false))
        assertThat(Appearance(reduceMotion = true).layoutFlags())
            .isEqualTo(LayoutFlags(compactLayout = false, shapedActions = false, reduceMotion = true))
    }
}
