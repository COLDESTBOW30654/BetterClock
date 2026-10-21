package de.jeanlucmakiola.clockula.domain.widget

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.upcomingAlarm
import org.junit.jupiter.api.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlin.time.toJavaInstant

class NextAlarmWidgetModelTest {

    private val zone: ZoneId = ZoneId.of("UTC")

    @Test
    fun `no alarms at all reads as empty`() {
        val model = NextAlarmWidgetPresenter.present(emptyList(), T0, zone)

        assertThat(model.hasAlarm).isFalse()
    }

    @Test
    fun `every alarm with no resolved fire time also reads as empty`() {
        val rows = listOf(upcomingAlarm(id = 1, nextFire = null), upcomingAlarm(id = 2, nextFire = null))

        val model = NextAlarmWidgetPresenter.present(rows, T0, zone)

        assertThat(model.hasAlarm).isFalse()
    }

    @Test
    fun `the first row with a resolved fire time wins, in list order`() {
        val fireAt = T0 + 2.hours
        val rows = listOf(
            upcomingAlarm(id = 1, nextFire = null, label = "no fire"),
            upcomingAlarm(id = 2, nextFire = fireAt, label = "Wake up"),
            upcomingAlarm(id = 3, nextFire = fireAt + 1.hours, label = "later"),
        )

        val model = NextAlarmWidgetPresenter.present(rows, T0, zone)

        assertThat(model.hasAlarm).isTrue()
        assertThat(model.label).isEqualTo("Wake up")
    }

    @Test
    fun `hour and minute are read in the given zone`() {
        val fireAt = T0 + 2.hours
        val rows = listOf(upcomingAlarm(nextFire = fireAt))

        val model = NextAlarmWidgetPresenter.present(rows, T0, zone)
        val expected = fireAt.toJavaTime(zone)

        assertThat(model.hour).isEqualTo(expected.hour)
        assertThat(model.minute).isEqualTo(expected.minute)
        assertThat(model.dayOfWeek).isEqualTo(expected.dayOfWeek)
    }

    @Test
    fun `a fire time later today is today`() {
        // T0 is 2023-11-14 22:13:20 UTC — one hour later is still the 14th.
        val rows = listOf(upcomingAlarm(nextFire = T0 + 1.hours))

        val model = NextAlarmWidgetPresenter.present(rows, T0, zone)

        assertThat(model.isToday).isTrue()
    }

    @Test
    fun `a fire time tomorrow is not today`() {
        val rows = listOf(upcomingAlarm(nextFire = T0 + 1.days))

        val model = NextAlarmWidgetPresenter.present(rows, T0, zone)

        assertThat(model.isToday).isFalse()
    }

    @Test
    fun `a fire time within the coming week names only its weekday`() {
        val rows = listOf(upcomingAlarm(nextFire = T0 + 6.days))

        val model = NextAlarmWidgetPresenter.present(rows, T0, zone)

        assertThat(model.date).isNull()
    }

    @Test
    fun `a fire time a week or more away carries its date, since a weekday would be ambiguous`() {
        val fireAt = T0 + 7.days
        val rows = listOf(upcomingAlarm(nextFire = fireAt))

        val model = NextAlarmWidgetPresenter.present(rows, T0, zone)

        assertThat(model.date).isEqualTo(fireAt.toJavaTime(zone).toLocalDate())
        assertThat(model.dateNeedsYear).isFalse()
    }

    @Test
    fun `a date in another year says so`() {
        // T0 is 2023-11-14; seven weeks on is 2024.
        val rows = listOf(upcomingAlarm(nextFire = T0 + 49.days))

        val model = NextAlarmWidgetPresenter.present(rows, T0, zone)

        assertThat(model.dateNeedsYear).isTrue()
    }

    private fun Instant.toJavaTime(zone: ZoneId): ZonedDateTime =
        ZonedDateTime.ofInstant(toJavaInstant(), zone)
}
