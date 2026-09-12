package de.jeanlucmakiola.clockula.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.live.LivePillMode
import de.jeanlucmakiola.clockula.domain.live.LivePillState
import de.jeanlucmakiola.clockula.domain.live.LivePillSubject
import de.jeanlucmakiola.clockula.ui.shell.LivePill
import de.jeanlucmakiola.clockula.ui.theme.ClockulaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration.Companion.minutes

/**
 * The pill's exit animation, which only a real composition can show: the state
 * the pill was showing is latched so the spring has something to animate away,
 * and for those few hundred milliseconds the body is still laid out and still
 * takes taps. A second tap in that window must not reach the subject that has
 * already gone — `timers.start(id)` on a timer the user just stopped restarts
 * it from its full duration.
 *
 * Compiled in the gate, run on a device (slice plan D18).
 */
@RunWith(AndroidJUnit4::class)
class LivePillInstrumentedTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val running = LivePillState(
        subject = LivePillSubject.TimerSubject(timerId = 7L, label = "Pasta"),
        mode = LivePillMode.RUNNING,
        value = 4.minutes,
        otherActiveTimers = 0,
    )

    private fun string(id: Int): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test
    fun aTapWhileThePillIsLeavingDoesNotReachTheOldSubject() {
        var stops = 0
        var primaryActions = 0
        val state = mutableStateOf<LivePillState?>(running)

        composeTestRule.setContent {
            ClockulaTheme {
                LivePill(
                    state = state.value,
                    onPrimaryAction = { primaryActions++ },
                    onStop = { stops++ },
                )
            }
        }

        composeTestRule.onAllNodesWithContentDescription(string(R.string.live_pill_stop))
            .onFirst()
            .performClick()
        assertThat(stops).isEqualTo(1)

        // The subject is gone; the exit spring has not finished playing.
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.runOnUiThread { state.value = null }
        composeTestRule.mainClock.advanceTimeByFrame()

        tapIfPresent(string(R.string.live_pill_stop))
        tapIfPresent(string(R.string.live_pill_pause))

        assertThat(listOf(stops, primaryActions)).containsExactly(1, 0).inOrder()
    }

    /**
     * Whether the body has already left the composition or is still springing
     * out, the promise is the same: nothing more happens. So the tap is made
     * only if there is something there to tap.
     */
    private fun tapIfPresent(contentDescription: String) {
        val nodes = composeTestRule.onAllNodesWithContentDescription(contentDescription)
        if (nodes.fetchSemanticsNodes().isNotEmpty()) nodes.onFirst().performClick()
    }
}
