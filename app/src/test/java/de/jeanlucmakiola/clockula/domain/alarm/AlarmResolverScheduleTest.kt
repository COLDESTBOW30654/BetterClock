package de.jeanlucmakiola.clockula.domain.alarm

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.testing.BERLIN
import de.jeanlucmakiola.clockula.testing.alarmAt
import de.jeanlucmakiola.clockula.testing.instantAt
import de.jeanlucmakiola.clockula.testing.offsetInstant
import de.jeanlucmakiola.clockula.testing.ringState
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * The resolver with a scheduled date or a pause on the alarm (#21): when it
 * rings, how it interacts with snooze, skip and the watermarks, and exactly
 * when each clears itself.
 */
class AlarmResolverScheduleTest {

    private fun resolve(
        alarm: Alarm,
        now: Instant,
        state: AlarmRingState = ringState(alarmId = alarm.id),
    ): AlarmResolution = AlarmResolver.resolve(alarm, state, now, BERLIN, ClockDefaults().alarmSilenceAfter)

    private fun date(iso: String): LocalDate = LocalDate.parse(iso)

    private fun scheduled(iso: String, hour: Int = 7, enabled: Boolean = true, skip: Boolean = false) =
        alarmAt(hour = hour, enabled = enabled, skipNextOccurrence = skip).copy(scheduledDate = date(iso))

    private fun paused(
        from: String,
        to: String,
        hour: Int = 7,
        minute: Int = 0,
        repeatDays: RepeatDays = RepeatDays.EVERY_DAY,
        enabled: Boolean = true,
        skip: Boolean = false,
    ) = alarmAt(hour = hour, minute = minute, repeatDays = repeatDays, enabled = enabled, skipNextOccurrence = skip)
        .copy(pause = PauseRange(date(from), date(to)))

    // --- a scheduled one-shot ---

    @Test
    fun `a scheduled one-shot resolves to its date, not to tomorrow`() {
        val resolution = resolve(scheduled("2026-06-18"), now = instantAt(BERLIN, "2026-06-10T06:00"))

        assertThat(resolution.nextFire).isEqualTo(offsetInstant("2026-06-18T07:00+02:00"))
        assertThat(resolution.source).isEqualTo(FireSource.OCCURRENCE)
        assertThat(resolution.clearScheduledDate).isFalse()
    }

    @Test
    fun `a scheduled occurrence delivered late still counts, through the grace window`() {
        val resolution = resolve(scheduled("2026-06-18"), now = instantAt(BERLIN, "2026-06-18T07:01"))

        assertThat(resolution.nextFire).isEqualTo(offsetInstant("2026-06-18T07:00+02:00"))
    }

    @Test
    fun `a scheduled date missed while the phone was off rings like a missed one-shot, the next day`() {
        val resolution = resolve(scheduled("2026-06-18"), now = instantAt(BERLIN, "2026-06-18T09:00"))

        assertThat(resolution.nextFire).isEqualTo(offsetInstant("2026-06-19T07:00+02:00"))
        assertThat(resolution.disableAlarm).isFalse()
        // Still the day itself: the date is kept until it can no longer matter.
        assertThat(resolution.clearScheduledDate).isFalse()
    }

    @Test
    fun `a scheduled date clears itself once it lies before every candidate`() {
        val dayAfter = resolve(scheduled("2026-06-18"), now = instantAt(BERLIN, "2026-06-19T09:00"))
        val twoDaysAfter = resolve(scheduled("2026-06-18"), now = instantAt(BERLIN, "2026-06-20T09:00"))

        assertThat(dayAfter.clearScheduledDate).isTrue()
        assertThat(twoDaysAfter.clearScheduledDate).isTrue()
        assertThat(twoDaysAfter.nextFire).isEqualTo(offsetInstant("2026-06-21T07:00+02:00"))
    }

    @Test
    fun `clearing a date never changes the fire time it resolved to`() {
        val now = instantAt(BERLIN, "2026-06-19T00:05")
        val alarm = scheduled("2026-06-18", hour = 23)

        val withDate = resolve(alarm, now)
        val without = resolve(alarm.copy(scheduledDate = null), now)

        assertThat(withDate.clearScheduledDate).isTrue()
        assertThat(withDate.nextFire).isEqualTo(without.nextFire)
    }

    @Test
    fun `a scheduled date on a disabled alarm still clears itself, and nothing fires`() {
        val resolution = resolve(scheduled("2026-06-18", enabled = false), now = instantAt(BERLIN, "2026-06-25T09:00"))

        assertThat(resolution.nextFire).isNull()
        assertThat(resolution.clearScheduledDate).isTrue()
    }

    @Test
    fun `a future date on a disabled alarm is kept for when it is switched back on`() {
        val resolution = resolve(scheduled("2026-06-18", enabled = false), now = instantAt(BERLIN, "2026-06-10T09:00"))

        assertThat(resolution.clearScheduledDate).isFalse()
    }

    @Test
    fun `the scheduled occurrence just handled is not re-rung, and the slot moves to the day after`() {
        val fired = offsetInstant("2026-06-18T07:00+02:00")
        val now = instantAt(BERLIN, "2026-06-18T07:00")

        val resolution = resolve(scheduled("2026-06-18"), now, ringState(handledOccurrence = fired))

        assertThat(resolution.nextFire).isEqualTo(offsetInstant("2026-06-19T07:00+02:00"))
    }

    @Test
    fun `a snoozed scheduled alarm keeps its snooze`() {
        val now = instantAt(BERLIN, "2026-06-18T07:05")
        val snooze = now + 5.minutes
        val state = ringState(
            snoozedUntil = snooze,
            snoozeCount = 1,
            handledOccurrence = offsetInstant("2026-06-18T07:00+02:00"),
        )

        val resolution = resolve(scheduled("2026-06-18"), now, state)

        assertThat(resolution.nextFire).isEqualTo(snooze)
        assertThat(resolution.source).isEqualTo(FireSource.SNOOZE)
    }

    @Test
    fun `skipping a scheduled one-shot dismisses it in advance, as for any one-shot`() {
        val resolution = resolve(scheduled("2026-06-18", skip = true), now = instantAt(BERLIN, "2026-06-10T06:00"))

        assertThat(resolution.nextFire).isNull()
        assertThat(resolution.disableAlarm).isTrue()
    }

    // --- a paused repeating alarm ---

    @Test
    fun `a paused alarm rings on the first day after the pause`() {
        val resolution = resolve(paused("2026-06-10", "2026-06-14"), now = instantAt(BERLIN, "2026-06-10T06:00"))

        assertThat(resolution.nextFire).isEqualTo(offsetInstant("2026-06-15T07:00+02:00"))
        assertThat(resolution.clearPause).isFalse()
    }

    @Test
    fun `a pause still ahead leaves the occurrences before it ringing`() {
        val resolution = resolve(paused("2026-06-12", "2026-06-14"), now = instantAt(BERLIN, "2026-06-10T06:00"))

        assertThat(resolution.nextFire).isEqualTo(offsetInstant("2026-06-10T07:00+02:00"))
    }

    @Test
    fun `skipping the next alarm of a paused one skips the first ring after the pause`() {
        val resolution = resolve(
            paused("2026-06-10", "2026-06-14", skip = true),
            now = instantAt(BERLIN, "2026-06-10T06:00"),
        )

        assertThat(resolution.state.skippedOccurrence).isEqualTo(offsetInstant("2026-06-15T07:00+02:00"))
        assertThat(resolution.nextFire).isEqualTo(offsetInstant("2026-06-16T07:00+02:00"))
    }

    @Test
    fun `a pause ending at midnight cannot let its last day ring late through the grace window`() {
        // 23:59 on the pause's last day is inside the 2-minute grace at 00:00:30.
        val now = offsetInstant("2026-06-15T00:00:30+02:00")

        val resolution = resolve(paused("2026-06-10", "2026-06-14", hour = 23, minute = 59), now)

        assertThat(resolution.nextFire).isEqualTo(offsetInstant("2026-06-15T23:59+02:00"))
        assertThat(resolution.clearPause).isFalse()
    }

    @Test
    fun `a pause clears itself only once it lies before every candidate`() {
        val alarm = paused("2026-06-10", "2026-06-14")

        val dayAfter = resolve(alarm, now = instantAt(BERLIN, "2026-06-15T09:00"))
        val twoDaysAfter = resolve(alarm, now = instantAt(BERLIN, "2026-06-16T09:00"))

        assertThat(dayAfter.clearPause).isFalse()
        assertThat(twoDaysAfter.clearPause).isTrue()
        assertThat(twoDaysAfter.nextFire).isEqualTo(offsetInstant("2026-06-17T07:00+02:00"))
    }

    @Test
    fun `an ended pause on a disabled alarm clears itself too`() {
        val resolution = resolve(paused("2026-06-01", "2026-06-03", enabled = false), now = instantAt(BERLIN, "2026-06-10T09:00"))

        assertThat(resolution.nextFire).isNull()
        assertThat(resolution.clearPause).isTrue()
    }

    @Test
    fun `a ringing paused alarm keeps ringing — the pause only shapes future occurrences`() {
        val now = instantAt(BERLIN, "2026-06-10T07:02")
        val state = ringState(ringingSince = now - 2.minutes, handledOccurrence = now - 2.minutes)

        val resolution = resolve(paused("2026-06-10", "2026-06-14"), now, state)

        assertThat(resolution.source).isEqualTo(FireSource.RESUMED_RING)
    }

    @Test
    fun `a paused weekday alarm whose pause covers the weekend resumes on Monday`() {
        // 2026-06-12 is a Friday; the pause covers Friday to Monday.
        val resolution = resolve(
            paused("2026-06-12", "2026-06-15", repeatDays = RepeatDays.WEEKDAYS),
            now = instantAt(BERLIN, "2026-06-12T06:00"),
        )

        assertThat(resolution.nextFire).isEqualTo(offsetInstant("2026-06-16T07:00+02:00"))
    }
}
