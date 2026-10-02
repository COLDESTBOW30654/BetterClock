package de.jeanlucmakiola.clockula.data.appicon

import android.content.pm.PackageManager
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * The pure decision logic behind the app-icon picker. The `PackageManager`
 * seam itself is exercised on-device; these pin the read interpretation and
 * the write order.
 */
class LauncherIconManagerTest {

    @Test
    fun `an enabled plain alias reads as PLAIN`() {
        assertThat(launcherIconFor(PackageManager.COMPONENT_ENABLED_STATE_ENABLED))
            .isEqualTo(LauncherIcon.PLAIN)
    }

    @Test
    fun `a default or disabled plain alias reads as BLOOM`() {
        assertThat(launcherIconFor(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT))
            .isEqualTo(LauncherIcon.BLOOM)
        assertThat(launcherIconFor(PackageManager.COMPONENT_ENABLED_STATE_DISABLED))
            .isEqualTo(LauncherIcon.BLOOM)
    }

    @Test
    fun `the write plan enables the target before disabling the other`() {
        assertThat(iconWritePlan(LauncherIcon.PLAIN)).containsExactly(
            IconAliasChange(LauncherIcon.PLAIN, enabled = true),
            IconAliasChange(LauncherIcon.BLOOM, enabled = false),
        ).inOrder()
        assertThat(iconWritePlan(LauncherIcon.BLOOM)).containsExactly(
            IconAliasChange(LauncherIcon.BLOOM, enabled = true),
            IconAliasChange(LauncherIcon.PLAIN, enabled = false),
        ).inOrder()
    }
}
