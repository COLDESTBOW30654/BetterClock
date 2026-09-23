package de.jeanlucmakiola.clockula.domain.interop

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.Ringtones
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import org.junit.jupiter.api.Test
import java.time.DayOfWeek

/**
 * `SET_ALARM`, extra by extra. The rule the whole milestone turns on: a value
 * that decides when something will ring in the future is **dropped** when it is
 * out of range, never clamped — clamping hour 25 to 23 sets an enabled alarm
 * for an hour nobody chose, which is the failure mode this app exists not to
 * have (M9 D5).
 */
class SetAlarmParsingTest {

    private fun parse(vararg pairs: Pair<String, Any?>): AlarmClockRequest.SetAlarm =
        AlarmClockRequests.parse(
            AlarmClockContract.ACTION_SET_ALARM,
            dataUri = null,
            extras = IntentExtras(mapOf(*pairs)),
        ) as AlarmClockRequest.SetAlarm

    private val hour = AlarmClockContract.EXTRA_HOUR
    private val minutes = AlarmClockContract.EXTRA_MINUTES
    private val message = AlarmClockContract.EXTRA_MESSAGE
    private val days = AlarmClockContract.EXTRA_DAYS
    private val ringtone = AlarmClockContract.EXTRA_RINGTONE
    private val vibrate = AlarmClockContract.EXTRA_VIBRATE
    private val skipUi = AlarmClockContract.EXTRA_SKIP_UI

    @Test
    fun `an hour and a minute make a complete spec`() {
        val request = parse(hour to 7, minutes to 30)

        assertThat(listOf(request.spec.time, request.spec.isComplete, request.skipUi))
            .containsExactly(TimeOfDay(7, 30), true, false).inOrder()
    }

    @Test
    fun `an absent minute is the contract's documented zero`() {
        assertThat(parse(hour to 7).spec.time).isEqualTo(TimeOfDay(7, 0))
    }

    @Test
    fun `an absent hour leaves the spec incomplete`() {
        val request = parse(minutes to 30)

        assertThat(listOf(request.spec.time, request.spec.isComplete))
            .containsExactly(null, false).inOrder()
    }

    @Test
    fun `an incomplete spec forces skipUi off, because the user must see the alarm`() {
        assertThat(parse(skipUi to true).skipUi).isFalse()
    }

    @Test
    fun `hour 24 is dropped, never clamped to 23`() {
        assertThat(parse(hour to 24).spec.time).isNull()
    }

    @Test
    fun `a negative hour is dropped`() {
        assertThat(parse(hour to -1).spec.time).isNull()
    }

    @Test
    fun `the largest possible hour is dropped`() {
        assertThat(parse(hour to Int.MAX_VALUE).spec.time).isNull()
    }

    @Test
    fun `minute 60 drops the whole time, rather than defaulting to zero`() {
        assertThat(parse(hour to 7, minutes to 60).spec.time).isNull()
    }

    @Test
    fun `a negative minute drops the whole time`() {
        assertThat(parse(hour to 7, minutes to -1).spec.time).isNull()
    }

    @Test
    fun `an hour sent as a String is not an hour`() {
        assertThat(parse(hour to "7").spec.time).isNull()
    }

    @Test
    fun `midnight is a complete spec`() {
        val request = parse(hour to 0, minutes to 0)

        assertThat(listOf(request.spec.time, request.spec.isComplete))
            .containsExactly(TimeOfDay(0, 0), true).inOrder()
    }

    @Test
    fun `the last minute of the day is a complete spec`() {
        val request = parse(hour to 23, minutes to 59)

        assertThat(listOf(request.spec.time, request.spec.isComplete))
            .containsExactly(TimeOfDay(23, 59), true).inOrder()
    }

    @Test
    fun `a complete spec keeps the skipUi the caller asked for`() {
        assertThat(parse(hour to 7, skipUi to true).skipUi).isTrue()
    }

    @Test
    fun `skipUi sent as a String is not skipUi`() {
        assertThat(parse(hour to 7, skipUi to "true").skipUi).isFalse()
    }

    @Test
    fun `a message becomes a sanitised label`() {
        assertThat(parse(hour to 7, message to "  Gym\n ").spec.label).isEqualTo("Gym")
    }

    @Test
    fun `an absent message is an empty label`() {
        assertThat(parse(hour to 7).spec.label).isEmpty()
    }

    @Test
    fun `an overlong message is truncated`() {
        assertThat(parse(hour to 7, message to "x".repeat(1_000)).spec.label)
            .hasLength(InteropLimits.MAX_LABEL_LENGTH)
    }

    @Test
    fun `Calendar Monday through Friday is the weekdays mask`() {
        assertThat(parse(hour to 7, days to listOf(2, 3, 4, 5, 6)).spec.repeatDays)
            .isEqualTo(RepeatDays.WEEKDAYS)
    }

    @Test
    fun `Calendar one is Sunday`() {
        assertThat(parse(hour to 7, days to listOf(1)).spec.repeatDays)
            .isEqualTo(RepeatDays.of(DayOfWeek.SUNDAY))
    }

    @Test
    fun `Calendar seven is Saturday`() {
        assertThat(parse(hour to 7, days to listOf(7)).spec.repeatDays)
            .isEqualTo(RepeatDays.of(DayOfWeek.SATURDAY))
    }

    @Test
    fun `all seven Calendar days are every day`() {
        assertThat(parse(hour to 7, days to listOf(1, 2, 3, 4, 5, 6, 7)).spec.repeatDays)
            .isEqualTo(RepeatDays.EVERY_DAY)
    }

    @Test
    fun `Calendar Sunday and Saturday are the weekend`() {
        assertThat(parse(hour to 7, days to listOf(1, 7)).spec.repeatDays).isEqualTo(RepeatDays.WEEKENDS)
    }

    @Test
    fun `a repeated day cannot be double-counted`() {
        assertThat(parse(hour to 7, days to listOf(2, 2, 2)).spec.repeatDays)
            .isEqualTo(RepeatDays.of(DayOfWeek.MONDAY))
    }

    @Test
    fun `a repeat list none of which survives leaves the spec incomplete`() {
        val complete = listOf(0, 8, -3, 99).map { parse(hour to 7, days to listOf(it)).spec.isComplete }

        assertThat(complete).containsExactly(false, false, false, false)
    }

    @Test
    fun `a partly valid repeat list keeps what survived and stays complete`() {
        val request = parse(hour to 7, days to listOf(2, 9))

        assertThat(listOf(request.spec.repeatDays, request.spec.isComplete))
            .containsExactly(RepeatDays.of(DayOfWeek.MONDAY), true).inOrder()
    }

    /**
     * `putStringArrayListExtra(EXTRA_DAYS, listOf("mon", "tue"))` sends a
     * non-empty list none of whose entries is a `Calendar` constant. Reading it
     * as "no repeat asked for" would set an enabled one-shot and the user would
     * miss every weekday after the first — the harm D8 exists to prevent, so
     * the spec is **incomplete** and the editor opens instead.
     */
    @Test
    fun `a repeat list of strings leaves the spec incomplete`() {
        val request = parse(hour to 7, days to listOf("mon", "tue"))

        assertThat(listOf(request.spec.repeatDays, request.spec.isComplete))
            .containsExactly(RepeatDays.NONE, false).inOrder()
    }

    @Test
    fun `a repeat list of nulls leaves the spec incomplete`() {
        assertThat(parse(hour to 7, days to listOf(null, null)).spec.isComplete).isFalse()
    }

    @Test
    fun `a repeat list of mixed types still repeats on the entries that survived`() {
        val request = parse(hour to 7, days to listOf("mon", 3, "sat"))

        assertThat(listOf(request.spec.repeatDays, request.spec.isComplete))
            .containsExactly(RepeatDays.of(DayOfWeek.TUESDAY), true).inOrder()
    }

    @Test
    fun `an explicitly empty repeat list is a one-shot alarm`() {
        val request = parse(hour to 7, days to emptyList<Int>())

        assertThat(listOf(request.spec.repeatDays, request.spec.isComplete))
            .containsExactly(RepeatDays.NONE, true).inOrder()
    }

    @Test
    fun `an absent repeat list is a one-shot alarm`() {
        val request = parse(hour to 7)

        assertThat(listOf(request.spec.repeatDays, request.spec.isComplete))
            .containsExactly(RepeatDays.NONE, true).inOrder()
    }

    @Test
    fun `a repeat extra of the wrong type reads as absent, not as malformed`() {
        val request = parse(hour to 7, days to 2)

        assertThat(listOf(request.spec.repeatDays, request.spec.isComplete))
            .containsExactly(RepeatDays.NONE, true).inOrder()
    }

    @Test
    fun `a repeat list sent as an int array still repeats`() {
        val request = parse(hour to 7, days to intArrayOf(2, 3, 4))

        assertThat(listOf(request.spec.repeatDays, request.spec.isComplete))
            .containsExactly(
                RepeatDays.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY),
                true,
            ).inOrder()
    }

    @Test
    fun `an int array none of which survives leaves the spec incomplete`() {
        assertThat(parse(hour to 7, days to intArrayOf(0, 99)).spec.isComplete).isFalse()
    }

    @Test
    fun `a repeat entry of the wrong type is dropped on its own`() {
        assertThat(parse(hour to 7, days to listOf(2, "3")).spec.repeatDays)
            .isEqualTo(RepeatDays.of(DayOfWeek.MONDAY))
    }

    @Test
    fun `the silent ringtone sentinel survives parsing`() {
        assertThat(parse(hour to 7, ringtone to "silent").spec.ringtoneUri)
            .isEqualTo(Ringtones.SILENT_URI)
    }

    @Test
    fun `a content ringtone URI survives parsing`() {
        assertThat(parse(hour to 7, ringtone to "content://media/42").spec.ringtoneUri)
            .isEqualTo("content://media/42")
    }

    @Test
    fun `an unusable sound is dropped and never blocks the alarm`() {
        val request = parse(hour to 7, ringtone to "file:///a.mp3")

        assertThat(listOf(request.spec.ringtoneUri, request.spec.isComplete))
            .containsExactly(null, true).inOrder()
    }

    @Test
    fun `an absent ringtone inherits the app default`() {
        assertThat(parse(hour to 7).spec.ringtoneUri).isNull()
    }

    @Test
    fun `vibrate true is carried`() {
        assertThat(parse(hour to 7, vibrate to true).spec.vibrate).isTrue()
    }

    @Test
    fun `an explicit vibrate false is a choice, and is kept`() {
        assertThat(parse(hour to 7, vibrate to false).spec.vibrate).isFalse()
    }

    @Test
    fun `an absent vibrate inherits rather than assuming true`() {
        assertThat(parse(hour to 7).spec.vibrate).isNull()
    }

    @Test
    fun `vibrate sent as an Int inherits`() {
        assertThat(parse(hour to 7, vibrate to 1).spec.vibrate).isNull()
    }

    @Test
    fun `an intent hostile in every extra at once parses to an empty, incomplete spec`() {
        val request = parse(
            hour to "x",
            minutes to 99,
            days to "mon",
            ringtone to "javascript:0",
            vibrate to "yes",
            message to "\u0001".repeat(5_000),
            skipUi to 1,
        )

        assertThat(
            listOf(
                request.spec.time,
                request.spec.repeatDays,
                request.spec.ringtoneUri,
                request.spec.vibrate,
                request.spec.label,
                request.skipUi,
            ),
        ).containsExactly(null, RepeatDays.NONE, null, null, "", false).inOrder()
    }
}
