package de.jeanlucmakiola.clockula.data.appicon

import android.content.pm.PackageManager
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.floret.android.activeLauncherAlias
import org.junit.jupiter.api.Test

/**
 * Clockula's side of the launcher switch: which alias each icon and name
 * combination is. The switching itself is floret's `LauncherAliasSwitcher`,
 * tested there; the `PackageManager` seam is exercised on-device.
 */
class LauncherEntryManagerTest {

    private val plainClock = LauncherEntry(LauncherIcon.PLAIN, LauncherName.CLOCK)

    @Test
    fun `every icon and name combination has its own alias`() {
        assertThat(LauncherEntry.ALL).hasSize(4)
        assertThat(LauncherEntry.ALL.map(::aliasName).toSet()).hasSize(4)
    }

    @Test
    fun `the Clock aliases keep the names they shipped with`() {
        assertThat(aliasName(LauncherEntry.DEFAULT)).isEqualTo("BloomIconAlias")
        assertThat(aliasName(plainClock)).isEqualTo("PlainIconAlias")
    }

    @Test
    fun `an install that chose the plain icon before the name option keeps it`() {
        // Only PlainIconAlias was ever switched on; the bloom was switched
        // off, and the brand aliases are new, so never touched.
        val states = LauncherEntry.ALL.associateWith { entry ->
            when (entry) {
                plainClock -> PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                LauncherEntry.DEFAULT -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                else -> PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            }
        }

        assertThat(activeLauncherAlias(states, LauncherEntry.DEFAULT)).isEqualTo(plainClock)
    }
}
