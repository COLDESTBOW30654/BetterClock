package de.jeanlucmakiola.clockula.ui.alarms

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.alarm.FireSource
import de.jeanlucmakiola.clockula.domain.format.NextFireLabel
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.localAt
import de.jeanlucmakiola.clockula.testing.offsetInstant
import de.jeanlucmakiola.clockula.testing.upcomingAlarm
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * The list is ordered by **time of day**, not by the engine's next-fire order:
 * an 07:00 and a 22:00 alarm would otherwise swap places at 07:00, reordering
 * rows under the user's thumb (M5 D13).
 */
class AlarmListRowsTest {

    private val now = offsetInstant("2026-06-10T20:00+02:00")
    private val sevenTomorrow = offsetInstant("2026-06-11T07:00+02:00")
    private val tenTonight = offsetInstant("2026-06-10T22:00+02:00")

    @Test
    fun `rows are ordered by time of day, not by next fire`() {
        val upcoming = listOf(
            upcomingAlarm(id = 2L, hour = 7, nextFire = sevenTomorrow),
            upcomingAlarm(id = 1L, hour = 22, nextFire = tenTonight),
        )

        val rows = AlarmListRows.from(upcoming, now, BERLIN)

        assertThat(rows.map { it.id }).containsExactly(2L, 1L).inOrder()
    }

    @Test
    fun `a disabled alarm keeps its place in the middle`() {
        val upcoming = listOf(
            upcomingAlarm(id = 1L, hour = 7, nextFire = sevenTomorrow),
            upcomingAlarm(id = 2L, hour = 12, enabled = false, nextFire = null, source = FireSource.NONE),
            upcomingAlarm(id = 3L, hour = 22, nextFire = tenTonight),
        )

        val rows = AlarmListRows.from(upcoming, now, BERLIN)

        assertThat(rows.map { it.id }).containsExactly(1L, 2L, 3L).inOrder()
    }

    @Test
    fun `the earliest next fire is the next alarm`() {
        val upcoming = listOf(
            upcomingAlarm(id = 1L, hour = 6, nextFire = now + 2.hours),
            upcomingAlarm(id = 2L, hour = 7, nextFire = now + 30.minutes),
            upcomingAlarm(id = 3L, hour = 8, enabled = false, nextFire = null, source = FireSource.NONE),
        )

        val rows = AlarmListRows.from(upcoming, now, BERLIN)

        assertThat(rows.filter { it.isNext }.map { it.id }).containsExactly(2L)
    }

    @Test
    fun `two alarms at the same next fire leave the mark on the lower id`() {
        val upcoming = listOf(
            upcomingAlarm(id = 9L, hour = 7, nextFire = now + 30.minutes),
            upcomingAlarm(id = 4L, hour = 8, nextFire = now + 30.minutes),
        )

        val rows = AlarmListRows.from(upcoming, now, BERLIN)

        assertThat(rows.filter { it.isNext }.map { it.id }).containsExactly(4L)
    }

    @Test
    fun `with nothing scheduled no row is the next one`() {
        val upcoming = listOf(
            upcomingAlarm(id = 1L, hour = 7, enabled = false, nextFire = null, source = FireSource.NONE),
            upcomingAlarm(id = 2L, hour = 8, enabled = false, nextFire = null, source = FireSource.NONE),
        )

        val rows = AlarmListRows.from(upcoming, now, BERLIN)

        assertThat(rows.none { it.isNext }).isTrue()
    }

    @Test
    fun `a ringing alarm is happening, not coming`() {
        val upcoming = listOf(
            upcomingAlarm(id = 1L, hour = 7, nextFire = null, source = FireSource.RESUMED_RING),
        )

        val row = AlarmListRows.from(upcoming, now, BERLIN).single()

        assertThat(listOf(row.ringing, row.isNext, row.nextFire))
            .containsExactly(true, false, NextFireLabel.NotScheduled)
            .inOrder()
    }

    @Test
    fun `a snoozed alarm counts down to its snooze instant`() {
        val upcoming = listOf(
            upcomingAlarm(id = 1L, hour = 7, nextFire = now + 7.minutes, source = FireSource.SNOOZE),
        )

        val row = AlarmListRows.from(upcoming, now, BERLIN).single()

        assertThat(row.snoozed to row.nextFire).isEqualTo(true to NextFireLabel.InMinutes(7))
    }

    @Test
    fun `only a repeating alarm can be skipping its next occurrence`() {
        val repeating = upcomingAlarm(
            id = 1L,
            hour = 7,
            repeatDays = RepeatDays.EVERY_DAY,
            skipNextOccurrence = true,
            nextFire = sevenTomorrow,
        )
        val oneShot = upcomingAlarm(id = 2L, hour = 8, skipNextOccurrence = true, nextFire = sevenTomorrow)

        val rows = AlarmListRows.from(listOf(repeating, oneShot), now, BERLIN)

        assertThat(rows.map { it.skippingNext }).containsExactly(true, false).inOrder()
    }

    @Test
    fun `a disabled alarm reads as not scheduled`() {
        val upcoming = listOf(
            upcomingAlarm(id = 1L, hour = 7, enabled = false, nextFire = null, source = FireSource.NONE),
        )

        val row = AlarmListRows.from(upcoming, now, BERLIN).single()

        assertThat(row.nextFire).isEqualTo(NextFireLabel.NotScheduled)
    }

    @Test
    fun `a blank label is carried through blank`() {
        val upcoming = listOf(upcomingAlarm(id = 1L, hour = 7, label = "", nextFire = sevenTomorrow))

        val row = AlarmListRows.from(upcoming, now, BERLIN).single()

        assertThat(row.label).isEmpty()
    }

    @Test
    fun `no alarms is an empty list, not a throw`() {
        val rows = AlarmListRows.from(emptyList(), now, BERLIN)

        assertThat(rows).isEmpty()
    }

    @Test
    fun `the repeat mask is carried through raw for the locale to summarise`() {
        val upcoming = listOf(
            upcomingAlarm(id = 1L, hour = 7, repeatDays = RepeatDays.WEEKDAYS, nextFire = sevenTomorrow),
        )

        val row = AlarmListRows.from(upcoming, now, BERLIN).single()

        assertThat(row.repeatDays).isEqualTo(RepeatDays.WEEKDAYS)
    }

    @Test
    fun `alarms at the same time of day are ordered by id`() {
        val upcoming = listOf(
            upcomingAlarm(id = 9L, hour = 7, nextFire = sevenTomorrow),
            upcomingAlarm(id = 4L, hour = 7, nextFire = sevenTomorrow),
        )

        val rows = AlarmListRows.from(upcoming, now, BERLIN)

        assertThat(rows.map { it.id }).containsExactly(4L, 9L).inOrder()
    }

    @Test
    fun `every countdown is measured against the one now it was given`() {
        val upcoming = listOf(
            upcomingAlarm(id = 1L, hour = 7, nextFire = now + 30.minutes),
            upcomingAlarm(id = 2L, hour = 8, nextFire = now + 90.minutes),
        )

        val rows = AlarmListRows.from(upcoming, now, BERLIN)

        assertThat(rows.map { it.nextFire })
            .containsExactly(NextFireLabel.InMinutes(30), NextFireLabel.InHoursMinutes(1, 30))
            .inOrder()
    }

    @Test
    fun `a row offers its Dismiss only inside the upcoming window`() {
        val inWindow = now + 90.minutes
        val upcoming = listOf(
            upcomingAlarm(id = 1L, hour = 21, minute = 30, nextFire = inWindow),
            upcomingAlarm(id = 2L, hour = 7, nextFire = sevenTomorrow),
            upcomingAlarm(id = 3L, hour = 20, minute = 30, nextFire = now + 30.minutes, source = FireSource.SNOOZE),
        )

        val rows = AlarmListRows.from(upcoming, now, BERLIN).associateBy { it.id }

        assertThat(rows.getValue(1L).dismissibleFireAt).isEqualTo(inWindow)
        assertThat(rows.getValue(2L).dismissibleFireAt).isNull()
        // A snoozed alarm is dismissed from its own notification, not as "upcoming".
        assertThat(rows.getValue(3L).dismissibleFireAt).isNull()
    }

    // --- #21: the scheduled date and the pause ---

    @Test
    fun `a scheduled date still ahead is carried to the row`() {
        val date = LocalDate.of(2026, 6, 18)
        val entry = upcomingAlarm(id = 1L, hour = 7, nextFire = sevenTomorrow)
        val scheduled = entry.copy(alarm = entry.alarm.copy(scheduledDate = date))

        val row = AlarmListRows.from(listOf(scheduled), now, BERLIN).single()

        assertThat(row.scheduledDate).isEqualTo(date)
    }

    @Test
    fun `a scheduled date that has gone by is not shown`() {
        val entry = upcomingAlarm(id = 1L, hour = 7, nextFire = sevenTomorrow)
        val stale = entry.copy(alarm = entry.alarm.copy(scheduledDate = LocalDate.of(2026, 6, 1)))

        val row = AlarmListRows.from(listOf(stale), now, BERLIN).single()

        assertThat(row.scheduledDate).isNull()
    }

    @Test
    fun `a pause still ahead has not begun, and one covering today has`() {
        val entry = upcomingAlarm(id = 1L, hour = 7, repeatDays = RepeatDays.EVERY_DAY, nextFire = sevenTomorrow)
        val today = now.localAt(BERLIN).toLocalDate()
        val ahead = PauseRange(today.plusDays(2), today.plusDays(4))
        val current = PauseRange(today, today.plusDays(4))

        val aheadRow = AlarmListRows.from(listOf(entry.copy(alarm = entry.alarm.copy(pause = ahead))), now, BERLIN)
            .single()
        val currentRow = AlarmListRows.from(listOf(entry.copy(alarm = entry.alarm.copy(pause = current))), now, BERLIN)
            .single()

        assertThat(aheadRow.pause to aheadRow.pauseBegun).isEqualTo(ahead to false)
        assertThat(currentRow.pause to currentRow.pauseBegun).isEqualTo(current to true)
    }

    @Test
    fun `an ended pause is not shown`() {
        val entry = upcomingAlarm(id = 1L, hour = 7, repeatDays = RepeatDays.EVERY_DAY, nextFire = sevenTomorrow)
        val today = now.localAt(BERLIN).toLocalDate()
        val ended = PauseRange(today.minusDays(4), today.minusDays(1))

        val row = AlarmListRows.from(listOf(entry.copy(alarm = entry.alarm.copy(pause = ended))), now, BERLIN).single()

        assertThat(row.pause).isNull()
    }
}
