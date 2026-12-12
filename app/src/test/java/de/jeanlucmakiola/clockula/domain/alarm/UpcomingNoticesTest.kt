package de.jeanlucmakiola.clockula.domain.alarm

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.testing.offsetInstant
import de.jeanlucmakiola.clockula.testing.upcomingAlarm
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * The upcoming-alarm window (#16): which alarms get a notice, and when the
 * engine next has to look. The engine and the alarm row both read it, so this
 * is where "the notification and the chip agree" is decided.
 */
class UpcomingNoticesTest {

    private val now = offsetInstant("2026-06-10T05:30+02:00")

    @Test
    fun `the lead is two hours, as in AOSP's clock`() {
        assertThat(UpcomingNotices.LEAD).isEqualTo(2.hours)
    }

    @Test
    fun `an occurrence inside the window gets a notice naming it`() {
        val fireAt = now + 90.minutes
        val plan = UpcomingNotices.plan(listOf(upcomingAlarm(id = 1L, nextFire = fireAt)), now)

        assertThat(plan.notices.map { it.alarm.id to it.fireAt }).containsExactly(1L to fireAt)
    }

    @Test
    fun `the window includes its opening instant and excludes the ring itself`() {
        assertThat(UpcomingNotices.isInWindow(now + 2.hours, FireSource.OCCURRENCE, now)).isTrue()
        assertThat(UpcomingNotices.isInWindow(now + 2.hours + 1.milliseconds, FireSource.OCCURRENCE, now))
            .isFalse()
        assertThat(UpcomingNotices.isInWindow(now, FireSource.OCCURRENCE, now)).isFalse()
        assertThat(UpcomingNotices.isInWindow(now - 1.minutes, FireSource.OCCURRENCE, now)).isFalse()
    }

    @Test
    fun `a snooze, a ring and a switched-off alarm get no notice`() {
        val soon = now + 5.minutes
        listOf(FireSource.SNOOZE, FireSource.RESUMED_RING, FireSource.NONE).forEach { source ->
            assertThat(UpcomingNotices.isInWindow(soon, source, now)).isFalse()
        }
        assertThat(UpcomingNotices.isInWindow(null, FireSource.OCCURRENCE, now)).isFalse()
    }

    @Test
    fun `several alarms in the window are each noticed, in the order they ring`() {
        val plan = UpcomingNotices.plan(
            listOf(
                upcomingAlarm(id = 3L, nextFire = now + 60.minutes),
                upcomingAlarm(id = 1L, nextFire = now + 100.minutes),
                upcomingAlarm(id = 2L, nextFire = now + 60.minutes),
            ),
            now,
        )

        assertThat(plan.notices.map { it.alarm.id }).containsExactly(2L, 3L, 1L).inOrder()
    }

    @Test
    fun `the next check is when the earliest window still to open opens`() {
        val plan = UpcomingNotices.plan(
            listOf(
                upcomingAlarm(id = 2L, nextFire = now + 5.hours),
                upcomingAlarm(id = 3L, nextFire = now + 3.hours),
                // A snooze's own notification covers it; no window to wait for.
                upcomingAlarm(id = 4L, nextFire = now + 150.minutes, source = FireSource.SNOOZE),
            ),
            now,
        )

        assertThat(plan.nextCheckAt).isEqualTo(now + 1.hours)
    }

    @Test
    fun `a noticed occurrence is looked at again once its fire grace has run out`() {
        val fireAt = now + 30.minutes
        val plan = UpcomingNotices.plan(
            listOf(
                upcomingAlarm(id = 1L, nextFire = fireAt),
                upcomingAlarm(id = 2L, nextFire = now + 5.hours),
            ),
            now,
        )

        // So a notice whose fire came late does not outlive its alarm.
        assertThat(plan.nextCheckAt).isEqualTo(fireAt + AlarmRing.FIRE_GRACE + 1.seconds)
    }

    @Test
    fun `an armed skip is looked at again once its occurrence has gone by`() {
        val skipped = now + 40.minutes
        val plan = UpcomingNotices.plan(
            listOf(upcomingAlarm(id = 1L, nextFire = now + 1.days)),
            now,
            pendingSkips = listOf(skipped),
        )

        // So the skip is spent then, not at tomorrow's window.
        assertThat(plan.nextCheckAt).isEqualTo(skipped + AlarmRing.FIRE_GRACE + 1.seconds)
    }

    @Test
    fun `nothing to come means no notice and no check`() {
        val plan = UpcomingNotices.plan(
            listOf(upcomingAlarm(id = 1L, enabled = false, nextFire = null, source = FireSource.NONE)),
            now,
        )

        assertThat(plan).isEqualTo(UpcomingNoticePlan(notices = emptyList(), nextCheckAt = null))
    }
}
