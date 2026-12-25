package de.jeanlucmakiola.clockula.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.ui.theme.miuixTabularSubtitleStyle
import top.yukonga.miuix.kmp.basic.NumberPicker
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import java.time.LocalDate
import java.time.YearMonth

/** 纯 JVM 辅助函数：返回指定年月的最大天数（含闰年 2 月判定）。 */
internal fun daysInYearMonth(year: Int, month: Int): Int {
    val safeMonth = month.coerceIn(1, 12)
    return YearMonth.of(year.coerceIn(1970, 2100), safeMonth).lengthOfMonth()
}

/** 24 小时制（0..23）转 12 小时制显示值（1..12）与下午标记。 */
internal fun to12Hour(hour24: Int): Pair<Int, Boolean> {
    val h = hour24.coerceIn(0, 23)
    val isPm = h >= 12
    val h12 = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
    }
    return h12 to isPm
}

/** 12 小时制（1..12）+ 下午标记转 24 小时制（0..23）。 */
internal fun to24Hour(hour12: Int, isPm: Boolean): Int {
    val h = hour12.coerceIn(1, 12)
    return when {
        !isPm && h == 12 -> 0
        isPm && h == 12 -> 12
        isPm -> h + 12
        else -> h
    }
}

/**
 * Miuix/HyperOS 经典滚轮时间选择弹窗（基于原生 `NumberPicker`）。
 * 支持 24 小时制与 12 小时制（AM / PM）。
 */
@Composable
internal fun MiuixTimeWheelDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    is24Hour: Boolean,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val (initH12, initPm) = to12Hour(initialHour)
    var hour24 by remember { mutableIntStateOf(initialHour.coerceIn(0, 23)) }
    var hour12 by remember { mutableIntStateOf(initH12) }
    var pmIndex by remember { mutableIntStateOf(if (initPm) 1 else 0) }
    var minute by remember { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }
    val numStyle = miuixTabularSubtitleStyle()

    WindowDialog(
        show = true,
        title = title,
        onDismissRequest = onDismiss,
        backgroundColor = MiuixTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!is24Hour) {
                    NumberPicker(
                        value = pmIndex,
                        onValueChange = { pmIndex = it },
                        range = 0..1,
                        label = { if (it == 0) "AM" else "PM" },
                        visibleItemCount = 3,
                        wrapAround = false,
                        textStyle = numStyle,
                        modifier = Modifier.weight(1f),
                    )
                    NumberPicker(
                        value = hour12,
                        onValueChange = { hour12 = it },
                        range = 1..12,
                        label = { it.toString().padStart(2, '0') },
                        visibleItemCount = 5,
                        wrapAround = true,
                        textStyle = numStyle,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    NumberPicker(
                        value = hour24,
                        onValueChange = { hour24 = it },
                        range = 0..23,
                        label = { it.toString().padStart(2, '0') },
                        visibleItemCount = 5,
                        wrapAround = true,
                        textStyle = numStyle,
                        modifier = Modifier.weight(1f),
                    )
                }
                MiuixText(
                    text = ":",
                    style = MiuixTheme.textStyles.title2,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                NumberPicker(
                    value = minute,
                    onValueChange = { minute = it },
                    range = 0..59,
                    label = { it.toString().padStart(2, '0') },
                    visibleItemCount = 5,
                    wrapAround = true,
                    textStyle = numStyle,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                AdaptiveTextButton(text = dismissLabel, onClick = onDismiss)
                AdaptiveTextButton(
                    text = confirmLabel,
                    primary = true,
                    onClick = {
                        val finalHour = if (is24Hour) hour24 else to24Hour(hour12, pmIndex == 1)
                        onConfirm(finalHour, minute)
                    },
                )
            }
        }
    }
}

/**
 * Miuix/HyperOS 经典三列时长滚轮弹窗（时 / 分 / 秒）。
 */
@Composable
internal fun MiuixDurationWheelDialog(
    title: String,
    initialHours: Int,
    initialMinutes: Int,
    initialSeconds: Int,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: (hours: Int, minutes: Int, seconds: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var hours by remember { mutableIntStateOf(initialHours.coerceIn(0, 99)) }
    var minutes by remember { mutableIntStateOf(initialMinutes.coerceIn(0, 59)) }
    var seconds by remember { mutableIntStateOf(initialSeconds.coerceIn(0, 59)) }
    val numStyle = miuixTabularSubtitleStyle()

    WindowDialog(
        show = true,
        title = title,
        onDismissRequest = onDismiss,
        backgroundColor = MiuixTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WheelColumn(
                    value = hours,
                    onValueChange = { hours = it },
                    range = 0..99,
                    unit = stringResource(R.string.timer_unit_hours),
                    textStyle = numStyle,
                    modifier = Modifier.weight(1f),
                )
                WheelColumn(
                    value = minutes,
                    onValueChange = { minutes = it },
                    range = 0..59,
                    unit = stringResource(R.string.timer_unit_minutes),
                    textStyle = numStyle,
                    modifier = Modifier.weight(1f),
                )
                WheelColumn(
                    value = seconds,
                    onValueChange = { seconds = it },
                    range = 0..59,
                    unit = stringResource(R.string.timer_unit_seconds),
                    textStyle = numStyle,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                AdaptiveTextButton(text = dismissLabel, onClick = onDismiss)
                AdaptiveTextButton(
                    text = confirmLabel,
                    primary = true,
                    onClick = { onConfirm(hours, minutes, seconds) },
                )
            }
        }
    }
}

@Composable
private fun WheelColumn(
    value: Int,
    onValueChange: (Int) -> Unit,
    range: IntRange,
    unit: String,
    textStyle: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        MiuixText(
            text = unit,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        NumberPicker(
            value = value,
            onValueChange = onValueChange,
            range = range,
            label = { it.toString().padStart(2, '0') },
            visibleItemCount = 5,
            wrapAround = true,
            textStyle = textStyle,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Miuix/HyperOS 经典三列日期滚轮弹窗（年 / 月 / 日，自动联动闰年与大小月天数）。
 */
@Composable
internal fun MiuixDateWheelDialog(
    title: String,
    initialDate: LocalDate,
    yearRange: IntRange = 2020..2100,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    var year by remember { mutableIntStateOf(initialDate.year.coerceIn(yearRange)) }
    var month by remember { mutableIntStateOf(initialDate.monthValue.coerceIn(1, 12)) }
    val maxDay = daysInYearMonth(year, month)
    var day by remember { mutableIntStateOf(initialDate.dayOfMonth.coerceIn(1, maxDay)) }
    val clampedDay = day.coerceIn(1, maxDay)
    val numStyle = miuixTabularSubtitleStyle()

    WindowDialog(
        show = true,
        title = title,
        onDismissRequest = onDismiss,
        backgroundColor = MiuixTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NumberPicker(
                    value = year,
                    onValueChange = {
                        year = it
                        day = day.coerceIn(1, daysInYearMonth(it, month))
                    },
                    range = yearRange,
                    label = { it.toString() },
                    visibleItemCount = 5,
                    wrapAround = false,
                    textStyle = numStyle,
                    modifier = Modifier.weight(1.25f),
                )
                NumberPicker(
                    value = month,
                    onValueChange = {
                        month = it
                        day = day.coerceIn(1, daysInYearMonth(year, it))
                    },
                    range = 1..12,
                    label = { it.toString().padStart(2, '0') },
                    visibleItemCount = 5,
                    wrapAround = true,
                    textStyle = numStyle,
                    modifier = Modifier.weight(1f),
                )
                NumberPicker(
                    value = clampedDay,
                    onValueChange = { day = it },
                    range = 1..maxDay,
                    label = { it.toString().padStart(2, '0') },
                    visibleItemCount = 5,
                    wrapAround = true,
                    textStyle = numStyle,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                AdaptiveTextButton(text = dismissLabel, onClick = onDismiss)
                AdaptiveTextButton(
                    text = confirmLabel,
                    primary = true,
                    onClick = { onConfirm(LocalDate.of(year, month, clampedDay)) },
                )
            }
        }
    }
}
