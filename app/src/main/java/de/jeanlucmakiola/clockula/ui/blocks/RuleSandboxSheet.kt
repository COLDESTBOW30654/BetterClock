package de.jeanlucmakiola.clockula.ui.blocks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.holiday.DayStreakAnalyzer
import de.jeanlucmakiola.clockula.domain.holiday.HolidayDayResolver
import de.jeanlucmakiola.clockula.domain.repeat.AlarmEvaluationContext
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAlarmEffect
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAlarmEvaluator
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAlarmProgram
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRuleEvaluator
import de.jeanlucmakiola.clockula.domain.repeat.RuleEvalTrace
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.alarms.ScheduleDatePickerDialog
import de.jeanlucmakiola.clockula.ui.common.AdaptiveFullScreenPicker
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSectionHeader
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalRepeatBlockColors
import de.jeanlucmakiola.floret.components.Position
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate

/**
 * 规则沙盒测试器（纯只读、绝不写库或误关闹钟）：
 * 任选测试日期与可选目标闹钟，显示当日节假日/连续区间统计、逐块积木真/假/数值跟踪及最终生效动作。
 */
@Composable
internal fun RuleSandboxSheet(
    today: LocalDate,
    holidays: HolidayDayResolver,
    singleRule: RepeatRule.Custom? = null,
    globalProgram: GlobalAlarmProgram? = null,
    alarms: List<Alarm> = emptyList(),
    onDismiss: () -> Unit,
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val colors = LocalRepeatBlockColors.current
    var testDate by remember { mutableStateOf(today) }
    var pickingDate by remember { mutableStateOf(false) }
    var selectedAlarmIdx by remember { mutableStateOf(0) }
    val selectedAlarm = alarms.getOrNull(selectedAlarmIdx)

    val analyzer = remember(holidays) { DayStreakAnalyzer(holidays) }
    val stats = remember(testDate, analyzer) { analyzer.analyze(testDate) }
    val ctx = remember(testDate, selectedAlarm, holidays, analyzer) {
        AlarmEvaluationContext(
            date = testDate,
            alarm = selectedAlarm,
            holidays = holidays,
            streakAnalyzer = analyzer,
        )
    }

    val singleResult: Pair<Boolean, RuleEvalTrace>? = remember(singleRule, ctx) {
        singleRule?.let { RepeatRuleEvaluator.evaluateWithTrace(it, ctx) }
    }
    val globalResult: GlobalAlarmEffect? = remember(globalProgram, ctx) {
        globalProgram?.let {
            GlobalAlarmEvaluator.evaluate(it.copy(enabled = true), ctx, captureTrace = true)
        }
    }
    val activeTrace = singleResult?.second ?: globalResult?.trace

    val textPrimary = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface
    val textMuted = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant
    val cardBg = if (isMiuix) MiuixTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainer

    AdaptiveFullScreenPicker(
        title = stringResource(R.string.block_sandbox_title),
        onDismiss = onDismiss,
    ) {
        AdaptiveGroupCard {
            AdaptiveRow(
                title = stringResource(R.string.block_sandbox_date),
                summary = testDate.toString(),
                position = if (alarms.isEmpty()) Position.Alone else Position.Top,
                showArrow = true,
                onClick = { pickingDate = true },
            )
            if (alarms.isNotEmpty() && globalProgram != null) {
                val alarmLabel = selectedAlarm?.let { a ->
                    val t = "%02d:%02d".format(a.time.hour, a.time.minute)
                    if (a.label.isBlank()) t else "$t · ${a.label}"
                } ?: "-"
                AdaptiveRow(
                    title = stringResource(R.string.block_sandbox_alarm),
                    summary = alarmLabel,
                    position = Position.Bottom,
                    showArrow = true,
                    onClick = { selectedAlarmIdx = (selectedAlarmIdx + 1) % alarms.size },
                )
            }
        }

        // 当日连续区间与节假日事实
        AdaptiveSectionHeader(stringResource(R.string.block_sandbox_day_facts))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(cardBg)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val dayKind = stringResource(
                if (stats.status.isWorkday) R.string.holiday_matcher_smart_workday
                else R.string.holiday_matcher_smart_rest_day,
            )
            val lenText = if (stats.runLengthTruncated) ">= ${stats.runLength}" else stats.runLength.toString()
            AdaptiveText(
                text = stringResource(
                    R.string.block_sandbox_streak_line,
                    dayKind,
                    stats.runIndexFromStart,
                    stats.runIndexFromEnd,
                    lenText,
                ),
                color = textPrimary,
                fontWeight = FontWeight.Medium,
            )
            AdaptiveText(
                text = stringResource(
                    R.string.block_sandbox_period_line,
                    stats.workdayIndexInWeek,
                    stats.workdaysInWeek,
                    stats.workdayIndexInMonth,
                    stats.workdayReverseIndexInMonth,
                ),
                color = textMuted,
            )
            if (stats.status.holidayName != null) {
                AdaptiveText(
                    text = stats.status.holidayName,
                    color = colors.holidayContainer,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // 结果摘要
        singleResult?.let { (matched, _) ->
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (matched) colors.tracePassBg else colors.traceFailBg)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AdaptiveText(
                    text = stringResource(
                        if (matched) R.string.block_sandbox_matched else R.string.block_sandbox_not_matched,
                    ),
                    color = colors.onBlockText,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        globalResult?.let { eff ->
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (eff.hasAnyEffect) colors.actionsFill else colors.traceFailBg)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AdaptiveText(
                    text = if (eff.matchedRuleNames.isNotEmpty()) {
                        stringResource(R.string.block_sandbox_global_hit, eff.matchedRuleNames.joinToString(", "))
                    } else {
                        stringResource(R.string.block_sandbox_global_none)
                    },
                    color = colors.onBlockText,
                    fontWeight = FontWeight.Bold,
                )
                if (eff.skipToday) AdaptiveText(stringResource(R.string.global_action_skip_today), color = colors.onBlockText)
                if (eff.muteOnly) AdaptiveText(stringResource(R.string.global_action_mute_only), color = colors.onBlockText)
                if (eff.shiftMinutes != 0) {
                    AdaptiveText(
                        stringResource(R.string.global_action_shift_minutes, eff.shiftMinutes),
                        color = colors.onBlockText,
                    )
                }
                eff.disableUntilReenabled?.let {
                    AdaptiveText(
                        stringResource(R.string.global_action_disable_alarm_preview),
                        color = colors.onBlockText,
                    )
                }
                eff.labelOverride?.let {
                    AdaptiveText(
                        stringResource(R.string.global_action_override_label, it.value),
                        color = colors.onBlockText,
                    )
                }
            }
        }

        // 逐块求值跟踪明细
        if (activeTrace != null && activeTrace.entries.isNotEmpty()) {
            AdaptiveSectionHeader(stringResource(R.string.block_sandbox_trace_title))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                activeTrace.entries.take(48).forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(cardBg)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AdaptiveText(
                            text = buildString {
                                append("#").append(entry.path)
                                entry.note?.takeIf(String::isNotBlank)?.let { append("  ·  ").append(it) }
                            },
                            color = textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        TraceResultBadge(
                            boolResult = entry.boolResult,
                            numberResult = entry.numberResult,
                            skipped = entry.skipped,
                            colors = colors,
                            passLabel = stringResource(R.string.block_trace_true),
                            failLabel = stringResource(R.string.block_trace_false),
                            skipLabel = stringResource(R.string.block_trace_skipped),
                        )
                    }
                }
            }
        }

        if (activeTrace != null && (activeTrace.finalBoolVars.isNotEmpty() || activeTrace.finalNumberVars.isNotEmpty())) {
            AdaptiveSectionHeader(stringResource(R.string.block_sandbox_vars_title))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(cardBg)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                activeTrace.finalBoolVars.forEach { (k, v) ->
                    AdaptiveText("$k = $v", color = textPrimary)
                }
                activeTrace.finalNumberVars.forEach { (k, v) ->
                    AdaptiveText("$k = $v", color = textPrimary)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }

    if (pickingDate) {
        ScheduleDatePickerDialog(
            initial = testDate,
            earliest = LocalDate.of(2020, 1, 1),
            onConfirm = {
                testDate = it
                pickingDate = false
            },
            onRemove = null,
            onDismiss = { pickingDate = false },
        )
    }
}
