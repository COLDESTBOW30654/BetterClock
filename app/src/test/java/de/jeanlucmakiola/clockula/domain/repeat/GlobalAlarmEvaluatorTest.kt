package de.jeanlucmakiola.clockula.domain.repeat

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.holiday.HolidayDayResolver
import de.jeanlucmakiola.clockula.domain.resolveSettings
import de.jeanlucmakiola.clockula.testing.fullAlarm
import org.junit.jupiter.api.Test
import java.time.LocalDate

class GlobalAlarmEvaluatorTest {

    private fun alarm(
        id: Long = 1L,
        time: TimeOfDay = TimeOfDay(7, 0),
        label: String = "工作起床",
        snoozeMinutes: Int? = 10,
        useGlobalRules: Boolean = true,
    ): Alarm = fullAlarm().copy(
        id = id,
        time = time,
        label = label,
        enabled = true,
        repeatDays = RepeatDays.WEEKDAYS,
        skipNextOccurrence = false,
        snoozeMinutes = snoozeMinutes,
        useGlobalRules = useGlobalRules,
    )

    @Test
    fun `priority FORCE_OVERRIDE beats per-alarm override while IF_UNSET respects it`() {
        val program = GlobalAlarmProgram(
            enabled = true,
            statements = listOf(
                GlobalStatement.IfThenElse(
                    id = "r1",
                    ruleName = "覆盖贪睡",
                    priority = RulePriority.IF_UNSET,
                    condition = RepeatCondition.AlarmLabelMatch(LabelMatchMode.CONTAINS, "工作"),
                    thenActions = listOf(
                        GlobalStatement.Action(GlobalAction.OverrideSnoozeMinutes(15), RulePriority.IF_UNSET),
                        GlobalStatement.Action(
                            GlobalAction.OverrideDismissChallenge(DismissChallenge.MATH),
                            RulePriority.FORCE_OVERRIDE,
                        ),
                    ),
                ),
            ),
        )
        val a = alarm(snoozeMinutes = 10)
        val eff = GlobalAlarmEvaluator.evaluate(
            program,
            AlarmEvaluationContext(LocalDate.of(2026, 10, 16), a, HolidayDayResolver.WEEKDAY_FALLBACK),
            captureTrace = true,
        )
        val base = a.resolveSettings(de.jeanlucmakiola.clockula.domain.ClockDefaults())
        val merged = eff.applyTo(a, base)
        assertThat(merged.snoozeMinutes).isEqualTo(10) // IF_UNSET kept alarm's 10
        assertThat(merged.dismissChallenge).isEqualTo(DismissChallenge.MATH) // FORCE_OVERRIDE won
        assertThat(eff.matchedRuleNames).containsExactly("覆盖贪睡")
        assertThat(eff.trace).isNotNull()
    }

    @Test
    fun `alarm opting out skips global rules completely`() {
        val program = GlobalAlarmProgram(
            enabled = true,
            statements = listOf(GlobalStatement.Action(GlobalAction.SkipToday)),
        )
        val eff = GlobalAlarmEvaluator.evaluate(
            program,
            AlarmEvaluationContext(
                LocalDate.of(2026, 10, 16),
                alarm(useGlobalRules = false),
                HolidayDayResolver.WEEKDAY_FALLBACK,
            ),
        )
        assertThat(eff.hasAnyEffect).isFalse()
    }

    @Test
    fun `variables and StopMatching work across statements`() {
        val program = GlobalAlarmProgram(
            enabled = true,
            variables = listOf(AlarmVariableDecl("early", VariableType.BOOLEAN, initialBool = false)),
            statements = listOf(
                GlobalStatement.SetBoolVar(
                    "early",
                    RepeatCondition.AlarmTimeCompare(TimeCompareOp.BEFORE, TimeOfDay(7, 30)),
                ),
                GlobalStatement.IfThenElse(
                    id = "r1",
                    ruleName = "早闹钟提前",
                    condition = RepeatCondition.VarBoolRead("early"),
                    thenActions = listOf(
                        GlobalStatement.Action(GlobalAction.ShiftMinutes(-20)),
                        GlobalStatement.Action(GlobalAction.StopMatching),
                    ),
                ),
                GlobalStatement.IfThenElse(
                    id = "r2",
                    ruleName = "不应命中",
                    condition = RepeatCondition.AlarmKindMatch(repeatingOnly = true),
                    thenActions = listOf(GlobalStatement.Action(GlobalAction.MuteOnly)),
                ),
            ),
        )
        val eff = GlobalAlarmEvaluator.evaluate(
            program,
            AlarmEvaluationContext(LocalDate.of(2026, 10, 16), alarm(time = TimeOfDay(7, 0))),
            captureTrace = true,
        )
        assertThat(eff.shiftMinutes).isEqualTo(-20)
        assertThat(eff.muteOnly).isFalse()
        assertThat(eff.matchedRuleNames).containsExactly("早闹钟提前")
    }

    @Test
    fun `disable action sets marker on effect without mutating alarm object`() {
        val program = GlobalAlarmProgram(
            enabled = true,
            statements = listOf(
                GlobalStatement.IfThenElse(
                    id = "d1",
                    ruleName = "临时停用",
                    condition = RepeatCondition.AlarmIdMatch(setOf(42L)),
                    thenActions = listOf(GlobalStatement.Action(GlobalAction.DisableUntilReenabled("临时停用"))),
                ),
            ),
        )
        val target = alarm(id = 42L)
        val eff = GlobalAlarmEvaluator.evaluate(
            program,
            AlarmEvaluationContext(LocalDate.of(2026, 10, 16), target),
        )
        assertThat(eff.disableUntilReenabled).isEqualTo("临时停用")
        assertThat(target.enabled).isTrue()
    }
}
