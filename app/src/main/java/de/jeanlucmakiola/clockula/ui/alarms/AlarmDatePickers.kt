package de.jeanlucmakiola.clockula.ui.alarms

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.AlarmDates
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextButton
import de.jeanlucmakiola.clockula.ui.common.daysInYearMonth
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.miuixTabularSubtitleStyle
import top.yukonga.miuix.kmp.basic.NumberPicker
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import java.time.LocalDate
import java.util.Formatter
import java.util.Locale

/**
 * The M3 pickers speak UTC-midnight millis; the app speaks [LocalDate]. The
 * translation is UTC on both sides, so a picked day is the same calendar day
 * whatever zone the phone is in.
 */
internal object PickerDates {
    private const val MILLIS_PER_DAY = 86_400_000L

    fun toMillis(date: LocalDate): Long = date.toEpochDay() * MILLIS_PER_DAY

    fun toDate(utcMillis: Long): LocalDate = LocalDate.ofEpochDay(Math.floorDiv(utcMillis, MILLIS_PER_DAY))

    /** [earliest] onwards, and never past [AlarmDates.MAX]: nothing in the past can be picked. */
    @OptIn(ExperimentalMaterial3Api::class)
    fun from(earliest: LocalDate): SelectableDates = object : SelectableDates {
        override fun isSelectableDate(utcTimeMillis: Long): Boolean {
            val date = toDate(utcTimeMillis)
            return !date.isBefore(earliest) && AlarmDates.isValid(date)
        }

        override fun isSelectableYear(year: Int): Boolean = year >= earliest.year
    }

    /**
     * The picker's default years, stretched to [selected] when an imported
     * date lies beyond them: an initial selection outside the range is
     * refused by the picker state with a throw.
     */
    fun yearRange(earliest: LocalDate, selected: LocalDate? = null): IntRange =
        earliest.year..maxOf(DatePickerDefaults.YearRange.last, selected?.year ?: earliest.year)
}

/**
 * Picks the one date a one-shot alarm rings on. [earliest] is the date of the
 * alarm's next occurrence, so neither a past day nor today-after-the-time-has-
 * gone can be chosen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScheduleDatePickerDialog(
    initial: LocalDate?,
    earliest: LocalDate,
    onConfirm: (LocalDate) -> Unit,
    onRemove: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val start = initial?.takeUnless { it.isBefore(earliest) }
    val yearRange = PickerDates.yearRange(earliest, start)
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        val initDate = start ?: earliest
        var picked by remember { mutableStateOf(initDate) }
        val confirmable = !picked.isBefore(earliest) && AlarmDates.isValid(picked)
        WindowDialog(
            show = true,
            title = stringResource(R.string.editor_schedule),
            onDismissRequest = onDismiss,
            backgroundColor = MiuixTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                MiuixDateWheelRow(
                    date = picked,
                    yearRange = yearRange,
                    onDateChange = { picked = it },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    if (onRemove != null) {
                        AdaptiveTextButton(text = stringResource(R.string.action_remove), onClick = onRemove)
                    }
                    AdaptiveTextButton(text = stringResource(R.string.action_cancel), onClick = onDismiss)
                    AdaptiveTextButton(
                        text = stringResource(R.string.action_ok),
                        primary = true,
                        enabled = confirmable,
                        onClick = { onConfirm(picked) },
                    )
                }
            }
        }
        return
    }
    val selectable = remember(earliest) { PickerDates.from(earliest) }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = start?.let(PickerDates::toMillis),
        initialDisplayedMonthMillis = PickerDates.toMillis(start ?: earliest),
        yearRange = yearRange,
        selectableDates = selectable,
    )
    val picked = state.selectedDateMillis
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { picked?.let { onConfirm(PickerDates.toDate(it)) } },
                enabled = picked != null,
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { DismissButtons(onRemove = onRemove, onDismiss = onDismiss) },
    ) {
        DatePicker(
            state = state,
            title = {
                Text(
                    text = stringResource(R.string.editor_schedule),
                    modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                )
            },
        )
    }
}

/**
 * Picks the days a repeating alarm stays quiet on. A start with no end is a
 * one-day pause. A pause already under way opens with its own start, so
 * reopening it to check it and confirming does not rewrite the days already
 * behind it. (Tapping a day starts a new range, as in any M3 range picker.)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PauseRangePickerDialog(
    initial: PauseRange?,
    today: LocalDate,
    onConfirm: (PauseRange) -> Unit,
    onRemove: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val start = initial?.start
    val end = initial?.end
    val earliest = start?.let { minOf(it, today) } ?: today
    val yearRange = PickerDates.yearRange(earliest, end)
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        var editingEnd by remember { mutableIntStateOf(0) }
        var rangeStart by remember { mutableStateOf(start ?: today) }
        var rangeEnd by remember { mutableStateOf(end ?: start ?: today) }
        val ordered = PauseRange.ordered(rangeStart, rangeEnd)
        val confirmable = !ordered.end.isBefore(today) && AlarmDates.isValid(ordered.end)
        WindowDialog(
            show = true,
            title = stringResource(R.string.editor_pause),
            onDismissRequest = onDismiss,
            backgroundColor = MiuixTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TabRowWithContour(
                    tabs = listOf(
                        scheduledDateText(rangeStart),
                        scheduledDateText(rangeEnd),
                    ),
                    selectedTabIndex = editingEnd,
                    onTabSelected = { editingEnd = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                MiuixDateWheelRow(
                    date = if (editingEnd == 0) rangeStart else rangeEnd,
                    yearRange = yearRange,
                    onDateChange = {
                        if (editingEnd == 0) rangeStart = it else rangeEnd = it
                    },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    if (onRemove != null) {
                        AdaptiveTextButton(text = stringResource(R.string.action_remove), onClick = onRemove)
                    }
                    AdaptiveTextButton(text = stringResource(R.string.action_cancel), onClick = onDismiss)
                    AdaptiveTextButton(
                        text = stringResource(R.string.action_ok),
                        primary = true,
                        enabled = confirmable,
                        onClick = { onConfirm(ordered) },
                    )
                }
            }
        }
        return
    }
    val selectable = remember(earliest) { PickerDates.from(earliest) }
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = start?.let(PickerDates::toMillis),
        initialSelectedEndDateMillis = end?.let(PickerDates::toMillis),
        initialDisplayedMonthMillis = PickerDates.toMillis(maxOf(start ?: today, today)),
        yearRange = yearRange,
        selectableDates = selectable,
    )
    val pickedStart = state.selectedStartDateMillis
    val pickedEnd = state.selectedEndDateMillis ?: pickedStart
    // A begun pause may keep its start in the past, but a range that is over
    // before today would pause nothing, so it cannot be confirmed.
    val confirmable = pickedEnd != null && !PickerDates.toDate(pickedEnd).isBefore(today)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    if (pickedStart != null && pickedEnd != null) {
                        onConfirm(PauseRange.ordered(PickerDates.toDate(pickedStart), PickerDates.toDate(pickedEnd)))
                    }
                },
                enabled = confirmable,
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { DismissButtons(onRemove = onRemove, onDismiss = onDismiss) },
    ) {
        DateRangePicker(
            state = state,
            modifier = Modifier.weight(1f),
            title = {
                Text(
                    text = stringResource(R.string.editor_pause),
                    modifier = Modifier.padding(start = 64.dp, end = 12.dp, top = 16.dp),
                )
            },
        )
    }
}

@Composable
private fun MiuixDateWheelRow(
    date: LocalDate,
    yearRange: IntRange,
    onDateChange: (LocalDate) -> Unit,
) {
    val maxDay = daysInYearMonth(date.year, date.monthValue)
    val style = miuixTabularSubtitleStyle()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NumberPicker(
            value = date.year.coerceIn(yearRange),
            onValueChange = { y ->
                onDateChange(LocalDate.of(y, date.monthValue, date.dayOfMonth.coerceIn(1, daysInYearMonth(y, date.monthValue))))
            },
            range = yearRange,
            label = { it.toString() },
            visibleItemCount = 5,
            wrapAround = false,
            textStyle = style,
            modifier = Modifier.weight(1.25f),
        )
        NumberPicker(
            value = date.monthValue,
            onValueChange = { m ->
                onDateChange(LocalDate.of(date.year, m, date.dayOfMonth.coerceIn(1, daysInYearMonth(date.year, m))))
            },
            range = 1..12,
            label = { it.toString().padStart(2, '0') },
            visibleItemCount = 5,
            wrapAround = true,
            textStyle = style,
            modifier = Modifier.weight(1f),
        )
        NumberPicker(
            value = date.dayOfMonth.coerceIn(1, maxDay),
            onValueChange = { d ->
                onDateChange(LocalDate.of(date.year, date.monthValue, d.coerceIn(1, maxDay)))
            },
            range = 1..maxDay,
            label = { it.toString().padStart(2, '0') },
            visibleItemCount = 5,
            wrapAround = true,
            textStyle = style,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Cancel, and — once there is something to take away — Remove beside it. */
@Composable
private fun DismissButtons(onRemove: (() -> Unit)?, onDismiss: () -> Unit) {
    Row {
        if (onRemove != null) {
            TextButton(onClick = onRemove) { Text(stringResource(R.string.action_remove)) }
        }
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
    }
}

/** "Wed, Oct 28" in the reader's locale; the year only when it is not this one. */
@Composable
internal fun scheduledDateText(date: LocalDate): String {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(date, configuration) { AlarmDateText.weekdayDate(context, Locale.getDefault(), date) }
}

/** "Oct 26 – 28", "Oct 30 – Nov 2" or "Oct 26": the platform's own localised range. */
@Composable
internal fun pauseRangeText(pause: PauseRange): String = formatDates(pause.start, pause.end, 0)

@Composable
private fun formatDates(start: LocalDate, end: LocalDate, extraFlags: Int): String {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(start, end, extraFlags, configuration) {
        AlarmDateText.format(context, Locale.getDefault(), start, end, extraFlags)
    }
}

/** The platform's localised dates, for the list, the editor and the widget alike. */
internal object AlarmDateText {
    /** "Wed, Oct 28"; the year only when it is not this one. */
    fun weekdayDate(context: Context, locale: Locale, date: LocalDate): String =
        format(context, locale, date, date, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY)

    fun format(context: Context, locale: Locale, start: LocalDate, end: LocalDate, extraFlags: Int): String {
        // Noon, not midnight: an end at exactly midnight reads to the platform
        // as "up to the start of that day" and would lose the range's last day.
        val noon = DateUtils.HOUR_IN_MILLIS * 12
        return DateUtils.formatDateRange(
            context,
            Formatter(StringBuilder(), locale),
            PickerDates.toMillis(start) + noon,
            PickerDates.toMillis(end) + noon,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or extraFlags,
            "UTC",
        ).toString()
    }
}
