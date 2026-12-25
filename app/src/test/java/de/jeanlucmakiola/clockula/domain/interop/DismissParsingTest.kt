package de.jeanlucmakiola.clockula.domain.interop

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * `DISMISS_ALARM`, `SNOOZE_ALARM`, `DISMISS_TIMER` and the two `SHOW_*`
 * actions. The ambiguity the contract says to "ask for clarification" about is
 * carried as **data** — both readings of a 0..12 hour with no `IS_PM` — so it
 * only ever reaches the user when the data cannot settle it (M9 D12).
 */
class DismissParsingTest {

    private fun dismiss(
        dataUri: String? = null,
        vararg pairs: Pair<String, Any?>,
    ): AlarmSearch =
        (
            AlarmClockRequests.parse(
                AlarmClockContract.ACTION_DISMISS_ALARM,
                dataUri,
                IntentExtras(mapOf(*pairs)),
            ) as AlarmClockRequest.DismissAlarm
            ).search

    private fun snooze(vararg pairs: Pair<String, Any?>): AlarmClockRequest.SnoozeAlarm =
        AlarmClockRequests.parse(
            AlarmClockContract.ACTION_SNOOZE_ALARM,
            dataUri = null,
            extras = IntentExtras(mapOf(*pairs)),
        ) as AlarmClockRequest.SnoozeAlarm

    private fun dismissTimer(dataUri: String?): TimerSearch =
        (
            AlarmClockRequests.parse(
                AlarmClockContract.ACTION_DISMISS_TIMER,
                dataUri,
                IntentExtras.EMPTY,
            ) as AlarmClockRequest.DismissTimer
            ).search

    private val mode = AlarmClockContract.EXTRA_ALARM_SEARCH_MODE
    private val hour = AlarmClockContract.EXTRA_HOUR
    private val minutes = AlarmClockContract.EXTRA_MINUTES
    private val isPm = AlarmClockContract.EXTRA_IS_PM
    private val message = AlarmClockContract.EXTRA_MESSAGE
    private val duration = AlarmClockContract.EXTRA_ALARM_SNOOZE_DURATION

    @Test
    fun `no URI and no search mode is an unspecified search`() {
        assertThat(dismiss()).isEqualTo(AlarmSearch.Unspecified)
    }

    @Test
    fun `the next mode asks for the next alarm`() {
        assertThat(dismiss(null, mode to AlarmClockContract.SEARCH_MODE_NEXT)).isEqualTo(AlarmSearch.Next)
    }

    @Test
    fun `the all mode asks for every alarm`() {
        assertThat(dismiss(null, mode to AlarmClockContract.SEARCH_MODE_ALL)).isEqualTo(AlarmSearch.All)
    }

    @Test
    fun `the label mode carries the phrase`() {
        assertThat(dismiss(null, mode to AlarmClockContract.SEARCH_MODE_LABEL, message to "gym"))
            .isEqualTo(AlarmSearch.ByLabel("gym"))
    }

    @Test
    fun `the label mode with no phrase is unusable`() {
        assertThat(dismiss(null, mode to AlarmClockContract.SEARCH_MODE_LABEL))
            .isEqualTo(AlarmSearch.Unusable)
    }

    @Test
    fun `the label mode with a blank phrase is unusable`() {
        assertThat(dismiss(null, mode to AlarmClockContract.SEARCH_MODE_LABEL, message to "   "))
            .isEqualTo(AlarmSearch.Unusable)
    }

    @Test
    fun `an ambiguous morning hour carries both readings`() {
        assertThat(dismiss(null, mode to AlarmClockContract.SEARCH_MODE_TIME, hour to 7, minutes to 30))
            .isEqualTo(AlarmSearch.AtTime(450, 1_170))
    }

    @Test
    fun `an explicit AM settles the hour`() {
        assertThat(
            dismiss(null, mode to AlarmClockContract.SEARCH_MODE_TIME, hour to 7, minutes to 0, isPm to false),
        ).isEqualTo(AlarmSearch.AtTime(420, null))
    }

    @Test
    fun `an explicit PM settles the hour`() {
        assertThat(
            dismiss(null, mode to AlarmClockContract.SEARCH_MODE_TIME, hour to 7, minutes to 0, isPm to true),
        ).isEqualTo(AlarmSearch.AtTime(1_140, null))
    }

    @Test
    fun `twelve AM is midnight`() {
        assertThat(dismiss(null, mode to AlarmClockContract.SEARCH_MODE_TIME, hour to 12, isPm to false))
            .isEqualTo(AlarmSearch.AtTime(0, null))
    }

    @Test
    fun `twelve PM is noon`() {
        assertThat(dismiss(null, mode to AlarmClockContract.SEARCH_MODE_TIME, hour to 12, isPm to true))
            .isEqualTo(AlarmSearch.AtTime(720, null))
    }

    @Test
    fun `an afternoon hour is unambiguous and has no twin`() {
        assertThat(dismiss(null, mode to AlarmClockContract.SEARCH_MODE_TIME, hour to 19))
            .isEqualTo(AlarmSearch.AtTime(1_140, null))
    }

    @Test
    fun `a twenty-four hour reading wins over a contradictory AM flag`() {
        assertThat(dismiss(null, mode to AlarmClockContract.SEARCH_MODE_TIME, hour to 19, isPm to false))
            .isEqualTo(AlarmSearch.AtTime(1_140, null))
    }

    @Test
    fun `hour zero carries midnight and noon`() {
        assertThat(dismiss(null, mode to AlarmClockContract.SEARCH_MODE_TIME, hour to 0))
            .isEqualTo(AlarmSearch.AtTime(0, 720))
    }

    @Test
    fun `a minute with no hour is unusable, because we do not scan every hour`() {
        assertThat(dismiss(null, mode to AlarmClockContract.SEARCH_MODE_TIME, minutes to 30))
            .isEqualTo(AlarmSearch.Unusable)
    }

    @Test
    fun `an out-of-range hour is unusable`() {
        assertThat(dismiss(null, mode to AlarmClockContract.SEARCH_MODE_TIME, hour to 25))
            .isEqualTo(AlarmSearch.Unusable)
    }

    @Test
    fun `an out-of-range minute is unusable`() {
        assertThat(dismiss(null, mode to AlarmClockContract.SEARCH_MODE_TIME, hour to 7, minutes to 99))
            .isEqualTo(AlarmSearch.Unusable)
    }

    @Test
    fun `an unknown search mode is unusable`() {
        assertThat(dismiss(null, mode to "android.wibble")).isEqualTo(AlarmSearch.Unusable)
    }

    @Test
    fun `a search mode of the wrong type reads as absent`() {
        assertThat(dismiss(null, mode to 3)).isEqualTo(AlarmSearch.Unspecified)
    }

    @Test
    fun `a deeplink beats the search mode`() {
        assertThat(dismiss("betterclock://alarm/7", mode to AlarmClockContract.SEARCH_MODE_ALL))
            .isEqualTo(AlarmSearch.ById(7L))
    }

    /**
     * A URI that is present and unreadable is **not** "no URI". Falling through
     * to the search mode — or, with no mode, to the unspecified search's "every
     * enabled alarm" — lets a caller that named one alarm and got the id wrong
     * dismiss alarms it never named; with exactly one enabled alarm that
     * happens with no dialog and no UI at all.
     */
    @Test
    fun `a malformed deeplink names no alarm rather than falling through to the mode`() {
        assertThat(dismiss("betterclock://alarm/x", mode to AlarmClockContract.SEARCH_MODE_ALL))
            .isEqualTo(AlarmSearch.Unusable)
    }

    @Test
    fun `a mistyped id names no alarm rather than every enabled one`() {
        assertThat(dismiss("betterclock://alarm/0")).isEqualTo(AlarmSearch.Unusable)
    }

    @Test
    fun `a foreign URI names no alarm`() {
        assertThat(dismiss("http://evil.example/alarm/7")).isEqualTo(AlarmSearch.Unusable)
    }

    @Test
    fun `a timer deeplink names no alarm`() {
        assertThat(dismiss("betterclock://timer/7")).isEqualTo(AlarmSearch.Unusable)
    }

    @Test
    fun `a blank URI is no URI at all`() {
        assertThat(dismiss("   ", mode to AlarmClockContract.SEARCH_MODE_ALL))
            .isEqualTo(AlarmSearch.All)
    }

    @Test
    fun `a snooze with no duration uses the alarm's own`() {
        assertThat(snooze().minutes).isNull()
    }

    @Test
    fun `a snooze duration in range is carried`() {
        assertThat(snooze(duration to 5).minutes).isEqualTo(5)
    }

    @Test
    fun `a zero snooze is clamped up, because the alarm is sounding now`() {
        assertThat(snooze(duration to 0).minutes).isEqualTo(1)
    }

    @Test
    fun `an enormous snooze is clamped down to an hour`() {
        assertThat(snooze(duration to 999).minutes).isEqualTo(60)
    }

    @Test
    fun `a negative snooze is clamped up`() {
        assertThat(snooze(duration to -20).minutes).isEqualTo(1)
    }

    @Test
    fun `a snooze duration sent as a String is no duration`() {
        assertThat(snooze(duration to "5").minutes).isNull()
    }

    @Test
    fun `dismissing timers with no URI means every expired one`() {
        assertThat(dismissTimer(null)).isEqualTo(TimerSearch.AllExpired)
    }

    @Test
    fun `a timer deeplink names that timer`() {
        assertThat(dismissTimer("betterclock://timer/3")).isEqualTo(TimerSearch.ById(3L))
    }

    /**
     * "No URI" and "a URI we cannot read" are different: treating the second as
     * the first dismisses — and for a transient timer **deletes** — every
     * expired timer the user had left standing, because one caller mistyped
     * one id.
     */
    @Test
    fun `an alarm deeplink names no timer, and does not mean all of them`() {
        assertThat(dismissTimer("betterclock://alarm/3")).isEqualTo(TimerSearch.Unusable)
    }

    @Test
    fun `a mistyped timer id names no timer, and does not mean all of them`() {
        assertThat(dismissTimer("betterclock://timer/abc")).isEqualTo(TimerSearch.Unusable)
    }

    @Test
    fun `the two show actions name a surface and read no extra`() {
        val hostile = IntentExtras(mapOf(hour to 7, mode to AlarmClockContract.SEARCH_MODE_ALL))

        val shown = listOf(
            AlarmClockRequests.parse(AlarmClockContract.ACTION_SHOW_ALARMS, null, hostile),
            AlarmClockRequests.parse(AlarmClockContract.ACTION_SHOW_TIMERS, null, hostile),
        )

        assertThat(shown).containsExactly(
            AlarmClockRequest.Show(InteropSurface.ALARMS),
            AlarmClockRequest.Show(InteropSurface.TIMERS),
        ).inOrder()
    }

    @Test
    fun `every action parses to something, and only ours parse to something supported`() {
        val inputs = AlarmClockContract.ACTIONS + listOf(null, "com.example.NONSENSE")

        val parsed = inputs.map { AlarmClockRequests.parse(it, null, IntentExtras.EMPTY) }

        assertThat(parsed.filter { it == AlarmClockRequest.Unsupported })
            .hasSize(2)
        assertThat(parsed.take(AlarmClockContract.ACTIONS.size).filter { it == AlarmClockRequest.Unsupported })
            .isEmpty()
    }
}
