package de.jeanlucmakiola.clockula.data.appicon

import android.content.pm.PackageManager
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.floret.android.activeLauncherAlias
import org.junit.jupiter.api.Test

/**
 * The app's side of the launcher switch: which alias each icon is.
 */
class LauncherEntryManagerTest {

    private val alternateIcon = LauncherEntry(LauncherIcon.BLOOM)

    @Test
    fun `every icon has its own alias`() {
        assertThat(LauncherEntry.ALL).hasSize(2)
        assertThat(LauncherEntry.ALL.map(::aliasName).toSet()).hasSize(2)
    }

    @Test
    fun `the default alias is the plain clock icon`() {
        assertThat(aliasName(LauncherEntry.DEFAULT)).isEqualTo("PlainIconAlias")
        assertThat(aliasName(alternateIcon)).isEqualTo("BloomIconAlias")
    }

    @Test
    fun `an install that chose the alternate icon keeps it`() {
        val states = LauncherEntry.ALL.associateWith { entry ->
            when (entry) {
                alternateIcon -> PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                LauncherEntry.DEFAULT -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                else -> PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            }
        }

        assertThat(activeLauncherAlias(states, LauncherEntry.DEFAULT)).isEqualTo(alternateIcon)
    }
}
