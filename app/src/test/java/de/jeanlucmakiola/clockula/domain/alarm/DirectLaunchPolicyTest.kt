package de.jeanlucmakiola.clockula.domain.alarm

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class DirectLaunchPolicyTest {

    private fun facts(
        phoneInUse: Boolean = true,
        appVisible: Boolean = false,
        screenShowing: Boolean = false,
        overOtherApps: Boolean = false,
        canDrawOverlays: Boolean = false,
        inCall: Boolean = false,
    ) = DirectLaunchFacts(phoneInUse, appVisible, screenShowing, overOtherApps, canDrawOverlays, inCall)

    private fun opens(facts: DirectLaunchFacts) = DirectLaunchPolicy.opensDirectly(facts)

    @Test
    fun `inside the app the screen opens directly`() {
        assertThat(opens(facts(appVisible = true))).isTrue()
    }

    @Test
    fun `over another app it stays a heads-up by default`() {
        assertThat(opens(facts())).isFalse()
        assertThat(opens(facts(canDrawOverlays = true))).isFalse()
    }

    @Test
    fun `over another app the setting needs the permission`() {
        assertThat(opens(facts(overOtherApps = true))).isFalse()
        assertThat(opens(facts(overOtherApps = true, canDrawOverlays = true))).isTrue()
    }

    @Test
    fun `a call is never covered from another app`() {
        assertThat(opens(facts(overOtherApps = true, canDrawOverlays = true, inCall = true))).isFalse()
    }

    @Test
    fun `a locked or dark phone is left to the full-screen intent`() {
        assertThat(opens(facts(phoneInUse = false, appVisible = true))).isFalse()
        assertThat(opens(facts(phoneInUse = false, overOtherApps = true, canDrawOverlays = true))).isFalse()
    }

    @Test
    fun `a screen already showing this ring is not reopened`() {
        assertThat(opens(facts(appVisible = true, screenShowing = true))).isFalse()
    }
}
