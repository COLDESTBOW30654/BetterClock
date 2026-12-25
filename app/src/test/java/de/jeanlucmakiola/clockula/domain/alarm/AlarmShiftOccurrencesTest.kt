package de.jeanlucmakiola.clockula.domain.alarm

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAction
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAlarmProgram
import de.jeanlucmakiola.clockula.domain.repeat.GlobalStatement
import de.jeanlucmakiola.clockula.domain.repeat.RepeatCondition
import de.jeanlucmakiola.clockula.testing.fullAlarm
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.time.Instant

class AlarmShiftOccurrencesTest {

    @Test
    fun `shift minutes across midnight forward and backward stays strictly monotonic`() {
        val zone = ZoneId.of("Asia/Shanghai")
        // 00:30 shifted by -60m -> previous evening 23:30
        val early = fullAlarm().copy(id = 1L, time = TimeOfDay(0, 30), label = "", enabled = true, repeatDays = RepeatDays.EVERY_DAY, skipNextOccurrence = false)
        val earlyProg = GlobalAlarmProgram(
            enabled = true,
            statements = listOf(GlobalStatement.Action(GlobalAction.ShiftMinutes(-60))),
        )
        val after = Instant.fromEpochMilliseconds(
            ZonedDateTime.of(2026, 10, 15, 22, 0, 0, 0, zone).toInstant().toEpochMilli(),
        )
        val earlySeq = AlarmOccurrences.sequenceWithEffects(
            time = early.time,
            repeatDays = early.repeatDays,
            after = after,
            zone = zone,
            alarm = early,
            globalProgram = earlyProg,
        ).take(3).toList()

        assertThat(earlySeq[0].baseDate).isEqualTo(LocalDate.of(2026, 10, 16))
        assertThat(earlySeq[0].instant).isEqualTo(
            AlarmOccurrences.at(LocalDate.of(2026, 10, 15), TimeOfDay(23, 30), zone),
        )
        assertThat(earlySeq[0].instant < earlySeq[1].instant).isTrue()
        assertThat(earlySeq[1].instant < earlySeq[2].instant).isTrue()

        // 23:30 shifted by +60m -> next morning 00:30
        val late = fullAlarm().copy(id = 2L, time = TimeOfDay(23, 30), label = "", enabled = true, repeatDays = RepeatDays.EVERY_DAY, skipNextOccurrence = false)
        val lateProg = GlobalAlarmProgram(
            enabled = true,
            statements = listOf(GlobalStatement.Action(GlobalAction.ShiftMinutes(60))),
        )
        val lateSeq = AlarmOccurrences.sequenceWithEffects(
            time = late.time,
            repeatDays = late.repeatDays,
            after = after,
            zone = zone,
            alarm = late,
            globalProgram = lateProg,
        ).take(3).toList()
        assertThat(lateSeq[0].baseDate).isEqualTo(LocalDate.of(2026, 10, 15))
        assertThat(lateSeq[0].instant).isEqualTo(
            AlarmOccurrences.at(LocalDate.of(2026, 10, 16), TimeOfDay(0, 30), zone),
        )
        assertThat(lateSeq[0].instant < lateSeq[1].instant).isTrue()
    }

    @Test
    fun `skipToday filters out matching day cleanly`() {
        val zone = ZoneId.of("Asia/Shanghai")
        val alarm = fullAlarm().copy(id = 3L, time = TimeOfDay(7, 0), label = "", enabled = true, repeatDays = RepeatDays.EVERY_DAY, skipNextOccurrence = false)
        val prog = GlobalAlarmProgram(
            enabled = true,
            statements = listOf(
                GlobalStatement.IfThenElse(
                    id = "s1",
                    ruleName = "跳过周五",
                    condition = RepeatCondition.DaysOfWeek(RepeatDays.of(DayOfWeek.FRIDAY)),
                    thenActions = listOf(GlobalStatement.Action(GlobalAction.SkipToday)),
                ),
            ),
        )
        val after = Instant.fromEpochMilliseconds(
            ZonedDateTime.of(2026, 10, 15, 20, 0, 0, 0, zone).toInstant().toEpochMilli(),
        )
        val next = AlarmOccurrences.sequenceWithEffects(
            time = alarm.time,
            repeatDays = alarm.repeatDays,
            after = after,
            zone = zone,
            alarm = alarm,
            globalProgram = prog,
        ).first()
        // 2026-10-16 is Friday (skipped) -> Saturday 2026-10-17
        assertThat(next.baseDate).isEqualTo(LocalDate.of(2026, 10, 17))
    }
}
