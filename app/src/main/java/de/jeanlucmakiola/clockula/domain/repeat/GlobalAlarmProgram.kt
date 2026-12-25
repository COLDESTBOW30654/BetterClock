package de.jeanlucmakiola.clockula.domain.repeat

import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.AlarmSettings
import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.alarm.VolumeButtonAction
import de.jeanlucmakiola.clockula.domain.holiday.DayStreakAnalyzer
import de.jeanlucmakiola.clockula.domain.holiday.HolidayDayResolver
import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter
import java.time.LocalDate
import kotlin.time.Duration

/** 全局规则单条覆盖优先级：强制覆盖单闹钟，或仅在单闹钟未单独设置时生效。 */
enum class RulePriority {
    FORCE_OVERRIDE,
    IF_UNSET,
}

/**
 * 「总闹钟高级自定义」程序根（事件帽型：`当评估闹钟时`）：
 * 支持声明布尔/数值变量、条件分支语句（`IfThenElse`）、变量赋值与默认兜底动作。
 */
data class GlobalAlarmProgram(
    val enabled: Boolean = false,
    val variables: List<AlarmVariableDecl> = emptyList(),
    val statements: List<GlobalStatement> = emptyList(),
) {
    companion object {
        val EMPTY: GlobalAlarmProgram = GlobalAlarmProgram()
    }
}

sealed interface GlobalStatement {
    data class SetBoolVar(val name: String, val value: RepeatCondition) : GlobalStatement
    data class SetNumberVar(val name: String, val value: NumberExpr) : GlobalStatement
    data class ChangeNumberVar(val name: String, val delta: NumberExpr) : GlobalStatement
    data class IfThenElse(
        val id: String,
        val ruleName: String,
        val priority: RulePriority = RulePriority.FORCE_OVERRIDE,
        val condition: RepeatCondition,
        val thenActions: List<GlobalStatement>,
        val elseActions: List<GlobalStatement> = emptyList(),
    ) : GlobalStatement
    data class Action(
        val effect: GlobalAction,
        val priority: RulePriority = RulePriority.FORCE_OVERRIDE,
    ) : GlobalStatement
}

sealed interface GlobalAction {
    data object SkipToday : GlobalAction
    data object MuteOnly : GlobalAction
    data class ShiftMinutes(val deltaMinutes: Int) : GlobalAction
    data class DisableUntilReenabled(val reasonLabel: String = "") : GlobalAction
    data class OverrideLabel(val label: String) : GlobalAction
    data class OverrideVibrate(val enabled: Boolean) : GlobalAction
    data class OverrideVolumeRamp(val seconds: Int) : GlobalAction
    data class OverrideSnoozeMinutes(val minutes: Int) : GlobalAction
    data class OverrideSnoozeLimit(val limit: Int) : GlobalAction
    data class OverrideDismissChallenge(val challenge: DismissChallenge) : GlobalAction
    data class OverrideRingtone(val uri: String?) : GlobalAction
    data class OverrideSilenceAfter(val minutes: Int) : GlobalAction
    data class OverrideVolumeButtons(val action: VolumeButtonAction) : GlobalAction
    data object StopMatching : GlobalAction
}

/** 带有优先级语义的可选覆盖项。 */
data class PrioritizedOverride<T>(
    val value: T,
    val priority: RulePriority,
) {
    /** 将该覆盖项合并至最终设置：[alarmOverride] 为 null 表示单闹钟未单独设置。 */
    fun apply(current: T, alarmHasOverride: Boolean): T = when (priority) {
        RulePriority.FORCE_OVERRIDE -> value
        RulePriority.IF_UNSET -> if (alarmHasOverride) current else value
    }
}

/** 单次日期评估产生的全局规则合成效果。 */
data class GlobalAlarmEffect(
    val skipToday: Boolean = false,
    val muteOnly: Boolean = false,
    val shiftMinutes: Int = 0,
    val disableUntilReenabled: String? = null,
    val labelOverride: PrioritizedOverride<String>? = null,
    val vibrateOverride: PrioritizedOverride<Boolean>? = null,
    val volumeRampSecondsOverride: PrioritizedOverride<Int>? = null,
    val snoozeMinutesOverride: PrioritizedOverride<Int>? = null,
    val snoozeLimitOverride: PrioritizedOverride<Int>? = null,
    val dismissChallengeOverride: PrioritizedOverride<DismissChallenge>? = null,
    val ringtoneUriOverride: PrioritizedOverride<String?>? = null,
    val silenceAfterMinutesOverride: PrioritizedOverride<Int>? = null,
    val volumeButtonsOverride: PrioritizedOverride<VolumeButtonAction>? = null,
    val matchedRuleNames: List<String> = emptyList(),
    val trace: RuleEvalTrace? = null,
) {
    val hasAnyEffect: Boolean
        get() = skipToday ||
            muteOnly ||
            shiftMinutes != 0 ||
            disableUntilReenabled != null ||
            labelOverride != null ||
            vibrateOverride != null ||
            volumeRampSecondsOverride != null ||
            snoozeMinutesOverride != null ||
            snoozeLimitOverride != null ||
            dismissChallengeOverride != null ||
            ringtoneUriOverride != null ||
            silenceAfterMinutesOverride != null ||
            volumeButtonsOverride != null

    /** 将本效果合入单闹钟解析后的 [AlarmSettings]。 */
    fun applyTo(alarm: Alarm, base: AlarmSettings): AlarmSettings = AlarmSettings(
        ringtoneUri = ringtoneUriOverride?.apply(base.ringtoneUri, alarm.ringtoneUri != null) ?: base.ringtoneUri,
        vibrate = vibrateOverride?.apply(base.vibrate, alarm.vibrate != null) ?: base.vibrate,
        snoozeMinutes = snoozeMinutesOverride?.apply(base.snoozeMinutes, alarm.snoozeMinutes != null) ?: base.snoozeMinutes,
        snoozeLimit = snoozeLimitOverride?.apply(base.snoozeLimit, alarm.snoozeLimit != null) ?: base.snoozeLimit,
        volumeRampSeconds = volumeRampSecondsOverride?.apply(base.volumeRampSeconds, alarm.volumeRampSeconds != null)
            ?: base.volumeRampSeconds,
        dismissChallenge = dismissChallengeOverride?.apply(base.dismissChallenge, alarm.dismissChallenge != null)
            ?: base.dismissChallenge,
    )

    fun effectiveLabel(alarm: Alarm): String =
        labelOverride?.apply(alarm.label, alarm.label.isNotBlank()) ?: alarm.label

    fun effectiveSilenceAfter(defaults: ClockDefaults): Duration =
        silenceAfterMinutesOverride?.let { SilenceAfter.window(it.value) } ?: defaults.alarmSilenceAfter

    fun effectiveVolumeButtons(defaults: ClockDefaults): VolumeButtonAction =
        volumeButtonsOverride?.value ?: defaults.volumeButtons

    companion object {
        val NONE: GlobalAlarmEffect = GlobalAlarmEffect()
    }
}

/** 单闹钟/全局规则求值上下文。 */
data class AlarmEvaluationContext(
    val date: LocalDate,
    val alarm: Alarm? = null,
    val holidays: HolidayDayResolver = HolidayDayResolver.WEEKDAY_FALLBACK,
    val streakAnalyzer: DayStreakAnalyzer = DayStreakAnalyzer(holidays),
)
