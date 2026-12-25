package de.jeanlucmakiola.clockula.data.repeat

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.alarm.VolumeButtonAction
import de.jeanlucmakiola.clockula.domain.repeat.AlarmVariableDecl
import de.jeanlucmakiola.clockula.domain.repeat.DayKindFilter
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAction
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAlarmProgram
import de.jeanlucmakiola.clockula.domain.repeat.GlobalStatement
import de.jeanlucmakiola.clockula.domain.repeat.RepeatCondition
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
import de.jeanlucmakiola.clockula.domain.repeat.RulePriority
import de.jeanlucmakiola.clockula.domain.repeat.StreakPosition
import de.jeanlucmakiola.clockula.domain.repeat.VariableType
import org.junit.jupiter.api.Test

class GlobalAlarmProgramCodecTest {

    @Test
    fun `round trips global alarm program and export import envelopes`() {
        val program = GlobalAlarmProgram(
            enabled = true,
            variables = listOf(AlarmVariableDecl("cnt", VariableType.NUMBER, initialNumber = 1)),
            statements = listOf(
                GlobalStatement.IfThenElse(
                    id = "r1",
                    ruleName = "休息日最后一天",
                    priority = RulePriority.FORCE_OVERRIDE,
                    condition = RepeatCondition.WorkdayStreakMatch(DayKindFilter.SMART_REST_DAY, StreakPosition.LAST_DAY),
                    thenActions = listOf(
                        GlobalStatement.Action(GlobalAction.ShiftMinutes(30)),
                        GlobalStatement.Action(GlobalAction.OverrideVibrate(false)),
                        GlobalStatement.Action(GlobalAction.OverrideVolumeRamp(20)),
                        GlobalStatement.Action(GlobalAction.OverrideSnoozeMinutes(15)),
                        GlobalStatement.Action(GlobalAction.OverrideSnoozeLimit(2)),
                        GlobalStatement.Action(GlobalAction.OverrideDismissChallenge(DismissChallenge.HOLD)),
                        GlobalStatement.Action(GlobalAction.OverrideSilenceAfter(5)),
                        GlobalStatement.Action(GlobalAction.OverrideVolumeButtons(VolumeButtonAction.SNOOZE)),
                        GlobalStatement.Action(GlobalAction.OverrideLabel("晚起")),
                        GlobalStatement.Action(GlobalAction.StopMatching),
                    ),
                ),
            ),
        )
        val encoded = GlobalAlarmProgramCodec.encode(program)
        assertThat(GlobalAlarmProgramCodec.decode(encoded)).isEqualTo(program)

        val exported = GlobalAlarmProgramCodec.exportGlobalProgram(program)
        assertThat(exported).contains("\"format\": \"betterclock-rule\"")
        assertThat(GlobalAlarmProgramCodec.importGlobalProgram(exported)).isEqualTo(program)

        val single = RepeatRule.Custom(
            root = RepeatCondition.WorkdayStreakMatch(DayKindFilter.SMART_WORKDAY, StreakPosition.LAST_DAY),
        )
        val exportedSingle = GlobalAlarmProgramCodec.exportSingleRule(single)
        assertThat(GlobalAlarmProgramCodec.importSingleRule(exportedSingle)).isEqualTo(single)
    }

    @Test
    fun `corrupt JSON degrades safely`() {
        assertThat(GlobalAlarmProgramCodec.decode("{bad")).isNull()
        assertThat(GlobalAlarmProgramCodec.decodeOrEmpty("{bad")).isEqualTo(GlobalAlarmProgram.EMPTY)
        assertThat(GlobalAlarmProgramCodec.importGlobalProgram("{\"format\":\"wrong\"}")).isNull()
        assertThat(GlobalAlarmProgramCodec.importSingleRule("{\"format\":\"wrong\"}")).isNull()
    }
}
