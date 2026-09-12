package de.jeanlucmakiola.clockula.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.MainActivity
import de.jeanlucmakiola.clockula.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What only a device can answer about the shell: that the four tabs really
 * compose, that a real system back press goes where the policy says, and that
 * the selected tab survives an activity recreation.
 *
 * Compiled in the gate, run on a device (slice plan D18).
 */
@RunWith(AndroidJUnit4::class)
class ShellInstrumentedTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private fun string(id: Int): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test
    fun allFourTabsAreDisplayed() {
        val labels = listOf(
            R.string.tab_alarms,
            R.string.tab_timers,
            R.string.tab_stopwatch,
            R.string.tab_world_clock,
        ).map(::string)

        labels.forEach { composeTestRule.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test
    fun tappingATabSwapsTheContent() {
        composeTestRule.onNodeWithText(string(R.string.tab_timers)).performClick()

        composeTestRule.onNodeWithText(string(R.string.timers_empty)).assertIsDisplayed()
        composeTestRule.onNodeWithText(string(R.string.alarms_empty)).assertDoesNotExist()
    }

    @Test
    fun backFromANonStartTabReturnsToAlarms() {
        composeTestRule.onNodeWithText(string(R.string.tab_stopwatch)).performClick()

        Espresso.pressBack()

        composeTestRule.onNodeWithText(string(R.string.alarms_empty)).assertIsDisplayed()
        assertThat(composeTestRule.activity.isFinishing).isFalse()
    }

    @Test
    fun backFromAlarmsLeavesTheApp() {
        Espresso.pressBackUnconditionally()

        composeTestRule.activityRule.scenario.onActivity { }
        assertThat(composeTestRule.activityRule.scenario.state).isEqualTo(Lifecycle.State.DESTROYED)
    }

    @Test
    fun theSelectedTabSurvivesRecreation() {
        composeTestRule.onNodeWithText(string(R.string.tab_world_clock)).performClick()

        composeTestRule.activityRule.scenario.recreate()

        composeTestRule.onNodeWithText(string(R.string.world_clocks_empty)).assertIsDisplayed()
    }
}
