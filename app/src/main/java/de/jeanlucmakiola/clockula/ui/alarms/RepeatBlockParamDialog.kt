package de.jeanlucmakiola.clockula.ui.alarms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.RepeatDaysOrder
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.calendar.SolarTerm
import de.jeanlucmakiola.clockula.domain.repeat.AlarmVariableDecl
import de.jeanlucmakiola.clockula.domain.repeat.CompareOp
import de.jeanlucmakiola.clockula.domain.repeat.DateMetricKind
import de.jeanlucmakiola.clockula.domain.repeat.DayKindFilter
import de.jeanlucmakiola.clockula.domain.repeat.HolidayMatcher
import de.jeanlucmakiola.clockula.domain.repeat.LabelMatchMode
import de.jeanlucmakiola.clockula.domain.repeat.LeapMonthMode
import de.jeanlucmakiola.clockula.domain.repeat.LunarSpecialKind
import de.jeanlucmakiola.clockula.domain.repeat.MathOp
import de.jeanlucmakiola.clockula.domain.repeat.NumberExpr
import de.jeanlucmakiola.clockula.domain.repeat.RepeatCondition
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRuleLimits
import de.jeanlucmakiola.clockula.domain.repeat.StreakPosition
import de.jeanlucmakiola.clockula.domain.repeat.TimeCompareOp
import de.jeanlucmakiola.clockula.domain.repeat.VariableType
import de.jeanlucmakiola.clockula.domain.repeat.WeekParityMode
import de.jeanlucmakiola.clockula.domain.repeat.WeekdayMatchMode
import de.jeanlucmakiola.clockula.domain.repeat.WorkdayPeriod
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.AdaptiveCheckbox
import de.jeanlucmakiola.clockula.ui.common.AdaptiveChip
import de.jeanlucmakiola.clockula.ui.common.AdaptiveDialog
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextButton
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextField
import de.jeanlucmakiola.clockula.ui.common.rememberLocale
import de.jeanlucmakiola.clockula.ui.common.rememberWeekStart
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate
import java.time.format.TextStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RepeatBlockParamDialog(
    initial: RepeatCondition,
    today: LocalDate,
    variables: List<AlarmVariableDecl> = emptyList(),
    onConfirm: (RepeatCondition) -> Unit,
    onDismiss: () -> Unit,
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val locale = rememberLocale()
    val weekStart = rememberWeekStart()
    var working by remember(initial) { mutableStateOf(initial) }
    val labelStyle = if (isMiuix) MiuixTheme.textStyles.footnote1 else MaterialTheme.typography.labelLarge
    val textColor = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface

    AdaptiveDialog(
        show = true,
        title = stringResource(R.string.block_editor_edit_params),
        onDismissRequest = onDismiss,
        confirmButton = {
            AdaptiveTextButton(
                text = stringResource(android.R.string.ok),
                primary = true,
                onClick = { onConfirm(working) },
            )
        },
        dismissButton = {
            AdaptiveTextButton(
                text = stringResource(android.R.string.cancel),
                onClick = onDismiss,
            )
        },
        content = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (val node = working) {
                    is RepeatCondition.AllOf -> {
                        LogicContainerChips(selected = "all", onSwitch = { kind ->
                            working = when (kind) {
                                "any" -> RepeatCondition.AnyOf(node.children)
                                "xor" -> RepeatCondition.Xor(node.children)
                                "at_least" -> RepeatCondition.AtLeastN(1, node.children)
                                else -> node
                            }
                        })
                    }
                    is RepeatCondition.AnyOf -> {
                        LogicContainerChips(selected = "any", onSwitch = { kind ->
                            working = when (kind) {
                                "all" -> RepeatCondition.AllOf(node.children)
                                "xor" -> RepeatCondition.Xor(node.children)
                                "at_least" -> RepeatCondition.AtLeastN(1, node.children)
                                else -> node
                            }
                        })
                    }
                    is RepeatCondition.Xor -> {
                        LogicContainerChips(selected = "xor", onSwitch = { kind ->
                            working = when (kind) {
                                "all" -> RepeatCondition.AllOf(node.children)
                                "any" -> RepeatCondition.AnyOf(node.children)
                                "at_least" -> RepeatCondition.AtLeastN(1, node.children)
                                else -> node
                            }
                        })
                    }
                    is RepeatCondition.AtLeastN -> {
                        var nText by remember(node.n) { mutableStateOf(node.n.toString()) }
                        LogicContainerChips(selected = "at_least", onSwitch = { kind ->
                            working = when (kind) {
                                "all" -> RepeatCondition.AllOf(node.children)
                                "any" -> RepeatCondition.AnyOf(node.children)
                                "xor" -> RepeatCondition.Xor(node.children)
                                else -> node
                            }
                        })
                        AdaptiveTextField(
                            value = nText,
                            onValueChange = {
                                nText = it
                                it.trim().toIntOrNull()?.coerceIn(1, 20)?.let { n -> working = node.copy(n = n) }
                            },
                            label = stringResource(R.string.block_param_at_least_n),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    is RepeatCondition.Not -> {
                        AdaptiveText(stringResource(R.string.block_not), color = textColor)
                    }
                    is RepeatCondition.IfThenElse -> {
                        AdaptiveText(stringResource(R.string.block_if_then_else_hint), color = textColor)
                    }
                    is RepeatCondition.DateOffset -> {
                        var offsetText by remember(node.offsetDays) { mutableStateOf(node.offsetDays.toString()) }
                        AdaptiveTextField(
                            value = offsetText,
                            onValueChange = {
                                offsetText = it
                                it.trim().toIntOrNull()
                                    ?.coerceIn(-RepeatRuleLimits.MAX_DATE_OFFSET, RepeatRuleLimits.MAX_DATE_OFFSET)
                                    ?.let { d -> working = node.copy(offsetDays = d) }
                            },
                            label = stringResource(R.string.block_param_date_offset),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(-2, -1, 1, 2, 7).forEach { preset ->
                                AdaptiveChip(
                                    selected = node.offsetDays == preset,
                                    onClick = {
                                        offsetText = preset.toString()
                                        working = node.copy(offsetDays = preset)
                                    },
                                    label = if (preset > 0) "+$preset" else preset.toString(),
                                )
                            }
                        }
                    }
                    is RepeatCondition.DaysOfWeek -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            RepeatDaysOrder.startingAt(weekStart).forEach { day ->
                                AdaptiveChip(
                                    selected = day in node.days,
                                    onClick = {
                                        val next = if (day in node.days) node.days - day else node.days + day
                                        working = node.copy(days = next)
                                    },
                                    label = day.getDisplayName(TextStyle.SHORT, locale),
                                )
                            }
                        }
                    }
                    is RepeatCondition.HolidayState -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            HolidayMatcher.entries.forEach { matcher ->
                                AdaptiveChip(
                                    selected = node.matcher == matcher,
                                    onClick = { working = node.copy(matcher = matcher) },
                                    label = holidayMatcherLabel(matcher),
                                )
                            }
                        }
                    }
                    is RepeatCondition.WorkdayStreakMatch -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DayKindFilter.entries.forEach { kind ->
                                AdaptiveChip(
                                    selected = node.target == kind,
                                    onClick = { working = node.copy(target = kind) },
                                    label = dayKindLabel(kind),
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StreakPosition.entries.forEach { pos ->
                                val label = when (pos) {
                                    StreakPosition.FIRST_DAY -> stringResource(R.string.streak_pos_first)
                                    StreakPosition.LAST_DAY -> stringResource(R.string.streak_pos_last)
                                    StreakPosition.NTH_FROM_START -> stringResource(R.string.streak_pos_nth_start)
                                    StreakPosition.NTH_FROM_END -> stringResource(R.string.streak_pos_nth_end)
                                }
                                AdaptiveChip(
                                    selected = node.position == pos,
                                    onClick = { working = node.copy(position = pos) },
                                    label = label,
                                )
                            }
                        }
                        if (node.position == StreakPosition.NTH_FROM_START || node.position == StreakPosition.NTH_FROM_END) {
                            var nthText by remember(node.nth) { mutableStateOf(node.nth.toString()) }
                            AdaptiveTextField(
                                value = nthText,
                                onValueChange = {
                                    nthText = it
                                    it.trim().toIntOrNull()?.coerceIn(1, 60)?.let { n -> working = node.copy(nth = n) }
                                },
                                label = stringResource(R.string.block_param_ordinal),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    is RepeatCondition.WorkdayPositionInPeriod -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WorkdayPeriod.entries.forEach { p ->
                                AdaptiveChip(
                                    selected = node.period == p,
                                    onClick = { working = node.copy(period = p) },
                                    label = stringResource(
                                        if (p == WorkdayPeriod.WEEK) R.string.period_week else R.string.period_month,
                                    ),
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AdaptiveCheckbox(
                                checked = node.fromEnd,
                                onCheckedChange = { working = node.copy(fromEnd = it) },
                            )
                            AdaptiveText(stringResource(R.string.block_param_from_end), color = textColor)
                        }
                        var idxText by remember(node.index) { mutableStateOf(node.index.toString()) }
                        AdaptiveTextField(
                            value = idxText,
                            onValueChange = {
                                idxText = it
                                val max = if (node.period == WorkdayPeriod.WEEK) 7 else 31
                                it.trim().toIntOrNull()?.coerceIn(1, max)?.let { n -> working = node.copy(index = n) }
                            },
                            label = stringResource(R.string.block_param_ordinal),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    is RepeatCondition.WorkdayWithWeekday -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DayKindFilter.entries.forEach { kind ->
                                AdaptiveChip(
                                    selected = node.target == kind,
                                    onClick = { working = node.copy(target = kind) },
                                    label = dayKindLabel(kind),
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WeekdayMatchMode.entries.forEach { mode ->
                                AdaptiveChip(
                                    selected = node.matchMode == mode,
                                    onClick = { working = node.copy(matchMode = mode) },
                                    label = stringResource(
                                        if (mode == WeekdayMatchMode.ON_DAY) R.string.weekday_match_on_day
                                        else R.string.weekday_match_run_contains,
                                    ),
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            RepeatDaysOrder.startingAt(weekStart).forEach { day ->
                                AdaptiveChip(
                                    selected = day in node.days,
                                    onClick = {
                                        val next = if (day in node.days) node.days - day else node.days + day
                                        working = node.copy(days = next)
                                    },
                                    label = day.getDisplayName(TextStyle.SHORT, locale),
                                )
                            }
                        }
                    }
                    is RepeatCondition.WeekParity -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AdaptiveChip(
                                selected = node.parity == WeekParityMode.ODD_WEEK,
                                onClick = { working = node.copy(parity = WeekParityMode.ODD_WEEK) },
                                label = stringResource(R.string.block_odd_week),
                            )
                            AdaptiveChip(
                                selected = node.parity == WeekParityMode.EVEN_WEEK,
                                onClick = { working = node.copy(parity = WeekParityMode.EVEN_WEEK) },
                                label = stringResource(R.string.block_even_week),
                            )
                        }
                    }
                    is RepeatCondition.QuarterOfYear -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (1..4).forEach { q ->
                                AdaptiveChip(
                                    selected = q in node.quarters,
                                    onClick = {
                                        val next = if (q in node.quarters) node.quarters - q else node.quarters + q
                                        working = node.copy(quarters = next)
                                    },
                                    label = "Q$q",
                                )
                            }
                        }
                    }
                    RepeatCondition.LeapYear -> {
                        AdaptiveText(stringResource(R.string.block_leap_year), color = textColor)
                    }
                    is RepeatCondition.DayOfYearRange -> {
                        var sText by remember(node.startDay) { mutableStateOf(node.startDay.toString()) }
                        var eText by remember(node.endDay) { mutableStateOf(node.endDay.toString()) }
                        AdaptiveTextField(
                            value = sText,
                            onValueChange = {
                                sText = it
                                it.trim().toIntOrNull()?.coerceIn(1, 366)?.let { n -> working = node.copy(startDay = n) }
                            },
                            label = stringResource(R.string.block_param_start_day_year),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        AdaptiveTextField(
                            value = eText,
                            onValueChange = {
                                eText = it
                                it.trim().toIntOrNull()?.coerceIn(1, 366)?.let { n -> working = node.copy(endDay = n) }
                            },
                            label = stringResource(R.string.block_param_end_day_year),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    is RepeatCondition.MonthDaysFromEnd -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            (1..15).forEach { d ->
                                AdaptiveChip(
                                    selected = d in node.offsets,
                                    onClick = {
                                        val next = if (d in node.offsets) node.offsets - d else node.offsets + d
                                        working = node.copy(offsets = next)
                                    },
                                    label = "-$d",
                                )
                            }
                        }
                    }
                    is RepeatCondition.YearlyDate -> {
                        var mText by remember(node.month) { mutableStateOf(node.month.toString()) }
                        var dText by remember(node.day) { mutableStateOf(node.day.toString()) }
                        AdaptiveTextField(
                            value = mText,
                            onValueChange = {
                                mText = it
                                it.trim().toIntOrNull()?.coerceIn(1, 12)?.let { n -> working = node.copy(month = n) }
                            },
                            label = stringResource(R.string.metric_month),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        AdaptiveTextField(
                            value = dText,
                            onValueChange = {
                                dText = it
                                it.trim().toIntOrNull()?.coerceIn(1, 31)?.let { n -> working = node.copy(day = n) }
                            },
                            label = stringResource(R.string.block_param_day_of_month),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    is RepeatCondition.EveryNDays -> {
                        var anchorText by remember(node.anchor) { mutableStateOf(node.anchor.toString()) }
                        var intervalText by remember(node.interval) { mutableStateOf(node.interval.toString()) }
                        AdaptiveTextField(
                            value = anchorText,
                            onValueChange = {
                                anchorText = it
                                runCatching { LocalDate.parse(it.trim()) }.getOrNull()?.let { d -> working = node.copy(anchor = d) }
                            },
                            label = stringResource(R.string.block_param_anchor),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        AdaptiveTextField(
                            value = intervalText,
                            onValueChange = {
                                intervalText = it
                                it.trim().toIntOrNull()?.coerceIn(1, 365)?.let { n -> working = node.copy(interval = n) }
                            },
                            label = stringResource(R.string.block_param_interval),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    is RepeatCondition.EveryNWeeks -> {
                        var anchorText by remember(node.anchor) { mutableStateOf(node.anchor.toString()) }
                        var intervalText by remember(node.interval) { mutableStateOf(node.interval.toString()) }
                        AdaptiveTextField(
                            value = anchorText,
                            onValueChange = {
                                anchorText = it
                                runCatching { LocalDate.parse(it.trim()) }.getOrNull()?.let { d -> working = node.copy(anchor = d) }
                            },
                            label = stringResource(R.string.block_param_anchor),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        AdaptiveTextField(
                            value = intervalText,
                            onValueChange = {
                                intervalText = it
                                it.trim().toIntOrNull()?.coerceIn(1, 365)?.let { n -> working = node.copy(interval = n) }
                            },
                            label = stringResource(R.string.block_param_interval),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            RepeatDaysOrder.startingAt(weekStart).forEach { day ->
                                AdaptiveChip(
                                    selected = day in node.days,
                                    onClick = {
                                        val next = if (day in node.days) node.days - day else node.days + day
                                        working = node.copy(days = next)
                                    },
                                    label = day.getDisplayName(TextStyle.SHORT, locale),
                                )
                            }
                        }
                    }
                    is RepeatCondition.EveryNMonths -> {
                        var anchorText by remember(node.anchor) { mutableStateOf(node.anchor.toString()) }
                        var intervalText by remember(node.interval) { mutableStateOf(node.interval.toString()) }
                        var dayText by remember(node.dayOfMonth) { mutableStateOf(node.dayOfMonth.toString()) }
                        AdaptiveTextField(
                            value = anchorText,
                            onValueChange = {
                                anchorText = it
                                runCatching { LocalDate.parse(it.trim()) }.getOrNull()?.let { d -> working = node.copy(anchor = d) }
                            },
                            label = stringResource(R.string.block_param_anchor),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        AdaptiveTextField(
                            value = intervalText,
                            onValueChange = {
                                intervalText = it
                                it.trim().toIntOrNull()?.coerceIn(1, 365)?.let { n -> working = node.copy(interval = n) }
                            },
                            label = stringResource(R.string.block_param_interval),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        AdaptiveTextField(
                            value = dayText,
                            onValueChange = {
                                dayText = it
                                it.trim().toIntOrNull()?.coerceIn(1, 31)?.let { d -> working = node.copy(dayOfMonth = d) }
                            },
                            label = stringResource(R.string.block_param_day_of_month),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    is RepeatCondition.DaysOfMonth -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AdaptiveCheckbox(
                                checked = node.includeLastDay,
                                onCheckedChange = { working = node.copy(includeLastDay = it) },
                            )
                            AdaptiveText(stringResource(R.string.block_param_include_last_day), color = textColor)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (day in 1..31) {
                                AdaptiveChip(
                                    selected = day in node.days,
                                    onClick = {
                                        val next = if (day in node.days) node.days - day else node.days + day
                                        working = node.copy(days = next)
                                    },
                                    label = day.toString(),
                                )
                            }
                        }
                    }
                    is RepeatCondition.NthWeekdayOfMonth -> {
                        val ordinals = listOf(1, 2, 3, 4, 5, -1)
                        AdaptiveText(stringResource(R.string.block_param_ordinal), style = labelStyle, color = textColor)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ordinals.forEach { ord ->
                                val label = if (ord == -1) stringResource(R.string.block_param_ordinal_last) else ord.toString()
                                AdaptiveChip(
                                    selected = node.ordinal == ord,
                                    onClick = { working = node.copy(ordinal = ord) },
                                    label = label,
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            RepeatDaysOrder.startingAt(weekStart).forEach { day ->
                                AdaptiveChip(
                                    selected = node.dayOfWeek == day,
                                    onClick = { working = node.copy(dayOfWeek = day) },
                                    label = day.getDisplayName(TextStyle.SHORT, locale),
                                )
                            }
                        }
                    }
                    is RepeatCondition.ExactDates -> {
                        var input by remember { mutableStateOf(today.toString()) }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AdaptiveTextField(
                                value = input,
                                onValueChange = { input = it },
                                label = "YYYY-MM-DD",
                                modifier = Modifier.weight(1f),
                            )
                            AdaptiveTextButton(
                                text = stringResource(R.string.block_param_add_date),
                                primary = true,
                                onClick = {
                                    runCatching { LocalDate.parse(input.trim()) }.getOrNull()?.let { d ->
                                        working = node.copy(dates = node.dates + d)
                                    }
                                },
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            node.dates.sorted().forEach { date ->
                                AdaptiveChip(
                                    selected = true,
                                    onClick = { working = node.copy(dates = node.dates - date) },
                                    label = date.toString(),
                                )
                            }
                        }
                    }
                    is RepeatCondition.DateRange -> {
                        var startText by remember(node.start) { mutableStateOf(node.start.toString()) }
                        var endText by remember(node.end) { mutableStateOf(node.end.toString()) }
                        AdaptiveTextField(
                            value = startText,
                            onValueChange = {
                                startText = it
                                runCatching { LocalDate.parse(it.trim()) }.getOrNull()?.let { d -> working = node.copy(start = d) }
                            },
                            label = stringResource(R.string.block_param_start_date),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        AdaptiveTextField(
                            value = endText,
                            onValueChange = {
                                endText = it
                                runCatching { LocalDate.parse(it.trim()) }.getOrNull()?.let { d -> working = node.copy(end = d) }
                            },
                            label = stringResource(R.string.block_param_end_date),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    is RepeatCondition.MonthsOfYear -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (month in 1..12) {
                                AdaptiveChip(
                                    selected = month in node.months,
                                    onClick = {
                                        val next = if (month in node.months) node.months - month else node.months + month
                                        working = node.copy(months = next)
                                    },
                                    label = month.toString(),
                                )
                            }
                        }
                    }
                    is RepeatCondition.LunarDateMatch -> {
                        AdaptiveText(stringResource(R.string.block_param_leap_mode), style = labelStyle, color = textColor)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LeapMonthMode.entries.forEach { mode ->
                                AdaptiveChip(
                                    selected = node.leapMode == mode,
                                    onClick = { working = node.copy(leapMode = mode) },
                                    label = leapMonthModeLabel(mode),
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AdaptiveCheckbox(
                                checked = node.includeLastDay,
                                onCheckedChange = { working = node.copy(includeLastDay = it) },
                            )
                            AdaptiveText(stringResource(R.string.block_param_include_lunar_last_day), color = textColor)
                        }
                        AdaptiveText(stringResource(R.string.block_param_lunar_months), style = labelStyle, color = textColor)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (m in 1..12) {
                                AdaptiveChip(
                                    selected = m in node.months,
                                    onClick = {
                                        val next = if (m in node.months) node.months - m else node.months + m
                                        working = node.copy(months = next)
                                    },
                                    label = m.toString(),
                                )
                            }
                        }
                        AdaptiveText(stringResource(R.string.block_param_lunar_days), style = labelStyle, color = textColor)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (d in 1..30) {
                                AdaptiveChip(
                                    selected = d in node.days,
                                    onClick = {
                                        val next = if (d in node.days) node.days - d else node.days + d
                                        working = node.copy(days = next)
                                    },
                                    label = d.toString(),
                                )
                            }
                        }
                    }
                    is RepeatCondition.LunarSpecialDay -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LunarSpecialKind.entries.forEach { kind ->
                                AdaptiveChip(
                                    selected = node.kind == kind,
                                    onClick = { working = node.copy(kind = kind) },
                                    label = lunarSpecialLabel(kind),
                                )
                            }
                        }
                    }
                    is RepeatCondition.SolarTermMatch -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SolarTerm.entries.forEach { term ->
                                AdaptiveChip(
                                    selected = term in node.terms,
                                    onClick = {
                                        val next = if (term in node.terms) node.terms - term else node.terms + term
                                        working = node.copy(terms = next)
                                    },
                                    label = solarTermLabel(term),
                                )
                            }
                        }
                    }
                    is RepeatCondition.SolarTermOffset -> {
                        var offsetText by remember(node.offsetDays) { mutableStateOf(node.offsetDays.toString()) }
                        AdaptiveTextField(
                            value = offsetText,
                            onValueChange = {
                                offsetText = it
                                it.trim().toIntOrNull()
                                    ?.coerceIn(-RepeatRuleLimits.MAX_SOLAR_TERM_OFFSET, RepeatRuleLimits.MAX_SOLAR_TERM_OFFSET)
                                    ?.let { d -> working = node.copy(offsetDays = d) }
                            },
                            label = stringResource(R.string.block_param_date_offset),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SolarTerm.entries.forEach { term ->
                                AdaptiveChip(
                                    selected = node.term == term,
                                    onClick = { working = node.copy(term = term) },
                                    label = solarTermLabel(term),
                                )
                            }
                        }
                    }
                    is RepeatCondition.CompareNumbers -> {
                        val numVars = variables.filter { it.type == VariableType.NUMBER }
                        AdaptiveText(stringResource(R.string.block_param_compare_left), style = labelStyle, color = textColor)
                        NumberExprQuickEditor(
                            expr = node.left,
                            numVars = numVars,
                            onChange = { working = node.copy(left = it) },
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CompareOp.entries.forEach { op ->
                                AdaptiveChip(
                                    selected = node.op == op,
                                    onClick = { working = node.copy(op = op) },
                                    label = compareOpSymbol(op),
                                )
                            }
                        }
                        AdaptiveText(stringResource(R.string.block_param_compare_right), style = labelStyle, color = textColor)
                        NumberExprQuickEditor(
                            expr = node.right,
                            numVars = numVars,
                            onChange = { working = node.copy(right = it) },
                        )
                    }
                    is RepeatCondition.VarBoolRead -> {
                        val boolVars = variables.filter { it.type == VariableType.BOOLEAN }
                        if (boolVars.isEmpty()) {
                            AdaptiveText(stringResource(R.string.block_vars_empty), color = textColor)
                        } else {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                boolVars.forEach { v ->
                                    AdaptiveChip(
                                        selected = node.name == v.name,
                                        onClick = { working = node.copy(name = v.name) },
                                        label = v.name,
                                    )
                                }
                            }
                        }
                    }
                    is RepeatCondition.AlarmTimeCompare -> {
                        var startText by remember(node.start) {
                            mutableStateOf("%02d:%02d".format(node.start.hour, node.start.minute))
                        }
                        var endText by remember(node.end) {
                            mutableStateOf(node.end?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "09:00")
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            TimeCompareOp.entries.forEach { op ->
                                val label = when (op) {
                                    TimeCompareOp.BEFORE -> "<"
                                    TimeCompareOp.AFTER -> ">"
                                    TimeCompareOp.AT_OR_BEFORE -> "<="
                                    TimeCompareOp.AT_OR_AFTER -> ">="
                                    TimeCompareOp.BETWEEN -> "~"
                                }
                                AdaptiveChip(
                                    selected = node.op == op,
                                    onClick = { working = node.copy(op = op) },
                                    label = label,
                                )
                            }
                        }
                        AdaptiveTextField(
                            value = startText,
                            onValueChange = {
                                startText = it
                                parseTimeOfDay(it)?.let { t -> working = node.copy(start = t) }
                            },
                            label = "HH:mm",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (node.op == TimeCompareOp.BETWEEN) {
                            AdaptiveTextField(
                                value = endText,
                                onValueChange = {
                                    endText = it
                                    parseTimeOfDay(it)?.let { t -> working = node.copy(end = t) }
                                },
                                label = "HH:mm",
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    is RepeatCondition.AlarmLabelMatch -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LabelMatchMode.entries.forEach { mode ->
                                val label = stringResource(
                                    when (mode) {
                                        LabelMatchMode.CONTAINS -> R.string.label_match_contains
                                        LabelMatchMode.STARTS_WITH -> R.string.label_match_starts
                                        LabelMatchMode.ENDS_WITH -> R.string.label_match_ends
                                        LabelMatchMode.EQUALS -> R.string.label_match_equals
                                    },
                                )
                                AdaptiveChip(
                                    selected = node.mode == mode,
                                    onClick = { working = node.copy(mode = mode) },
                                    label = label,
                                )
                            }
                        }
                        AdaptiveTextField(
                            value = node.query,
                            onValueChange = { working = node.copy(query = it) },
                            label = stringResource(R.string.editor_label_placeholder),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AdaptiveCheckbox(
                                checked = node.ignoreCase,
                                onCheckedChange = { working = node.copy(ignoreCase = it) },
                            )
                            AdaptiveText(stringResource(R.string.block_param_ignore_case), color = textColor)
                        }
                    }
                    is RepeatCondition.AlarmKindMatch -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AdaptiveChip(
                                selected = node.repeatingOnly,
                                onClick = { working = node.copy(repeatingOnly = true) },
                                label = stringResource(R.string.block_alarm_kind_repeating),
                            )
                            AdaptiveChip(
                                selected = !node.repeatingOnly,
                                onClick = { working = node.copy(repeatingOnly = false) },
                                label = stringResource(R.string.block_alarm_kind_once),
                            )
                        }
                    }
                    is RepeatCondition.AlarmIdMatch -> {
                        var text by remember(node.alarmIds) { mutableStateOf(node.alarmIds.sorted().joinToString(",")) }
                        AdaptiveTextField(
                            value = text,
                            onValueChange = {
                                text = it
                                val ids = it.split(',').mapNotNull { part -> part.trim().toLongOrNull() }.toSet()
                                working = node.copy(alarmIds = ids)
                            },
                            label = stringResource(R.string.block_param_alarm_ids),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LogicContainerChips(selected: String, onSwitch: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AdaptiveChip(selected == "all", stringResource(R.string.block_and), { onSwitch("all") })
        AdaptiveChip(selected == "any", stringResource(R.string.block_or), { onSwitch("any") })
        AdaptiveChip(selected == "xor", stringResource(R.string.block_xor), { onSwitch("xor") })
        AdaptiveChip(selected == "at_least", stringResource(R.string.block_at_least_short), { onSwitch("at_least") })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NumberExprQuickEditor(
    expr: NumberExpr,
    numVars: List<AlarmVariableDecl>,
    onChange: (NumberExpr) -> Unit,
) {
    var mode by remember(expr) {
        mutableStateOf(
            when (expr) {
                is NumberExpr.Literal -> "lit"
                is NumberExpr.DateMetric -> "metric"
                is NumberExpr.BinaryOp -> "op"
                is NumberExpr.VarNumberRead -> "var"
                else -> "metric"
            },
        )
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AdaptiveChip(mode == "metric", stringResource(R.string.num_expr_metric), {
            mode = "metric"
            onChange(NumberExpr.DateMetric(DateMetricKind.STREAK_INDEX_FROM_START))
        })
        AdaptiveChip(mode == "lit", stringResource(R.string.num_expr_literal), {
            mode = "lit"
            onChange(NumberExpr.Literal(1))
        })
        AdaptiveChip(mode == "op", stringResource(R.string.num_expr_binary), {
            mode = "op"
            onChange(
                NumberExpr.BinaryOp(
                    MathOp.MOD,
                    NumberExpr.DateMetric(DateMetricKind.ISO_WEEK_OF_YEAR),
                    NumberExpr.Literal(2),
                ),
            )
        })
        if (numVars.isNotEmpty()) {
            AdaptiveChip(mode == "var", stringResource(R.string.block_cat_variables), {
                mode = "var"
                onChange(NumberExpr.VarNumberRead(numVars.first().name))
            })
        }
    }
    when (expr) {
        is NumberExpr.Literal -> {
            var txt by remember(expr.value) { mutableStateOf(expr.value.toString()) }
            AdaptiveTextField(
                value = txt,
                onValueChange = {
                    txt = it
                    it.trim().toIntOrNull()?.let { n -> onChange(NumberExpr.Literal(n)) }
                },
                label = stringResource(R.string.num_expr_literal),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        is NumberExpr.DateMetric -> {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DateMetricKind.entries.forEach { m ->
                    AdaptiveChip(
                        selected = expr.metric == m,
                        onClick = { onChange(NumberExpr.DateMetric(m)) },
                        label = metricLabel(m),
                    )
                }
            }
        }
        is NumberExpr.BinaryOp -> {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MathOp.entries.forEach { op ->
                    AdaptiveChip(
                        selected = expr.op == op,
                        onClick = { onChange(expr.copy(op = op)) },
                        label = mathOpSymbol(op),
                    )
                }
            }
            var rightLit by remember(expr.right) {
                mutableStateOf((expr.right as? NumberExpr.Literal)?.value?.toString() ?: "2")
            }
            AdaptiveTextField(
                value = rightLit,
                onValueChange = {
                    rightLit = it
                    it.trim().toIntOrNull()?.let { n -> onChange(expr.copy(right = NumberExpr.Literal(n))) }
                },
                label = stringResource(R.string.num_expr_right_operand),
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(
                    DateMetricKind.STREAK_INDEX_FROM_START,
                    DateMetricKind.STREAK_LENGTH,
                    DateMetricKind.ISO_WEEK_OF_YEAR,
                    DateMetricKind.DAY_OF_MONTH,
                    DateMetricKind.DAYS_UNTIL_NEXT_STATUTORY_OFF,
                ).forEach { m ->
                    AdaptiveChip(
                        selected = (expr.left as? NumberExpr.DateMetric)?.metric == m,
                        onClick = { onChange(expr.copy(left = NumberExpr.DateMetric(m))) },
                        label = metricLabel(m),
                    )
                }
            }
        }
        is NumberExpr.VarNumberRead -> {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                numVars.forEach { v ->
                    AdaptiveChip(
                        selected = expr.name == v.name,
                        onClick = { onChange(NumberExpr.VarNumberRead(v.name)) },
                        label = v.name,
                    )
                }
            }
        }
        else -> Unit
    }
}

private fun parseTimeOfDay(text: String): TimeOfDay? {
    val parts = text.trim().split(":")
    if (parts.size != 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return TimeOfDay(h, m)
}
