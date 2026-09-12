package de.jeanlucmakiola.clockula.ui.alarms

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.RepeatDaysSummary
import de.jeanlucmakiola.clockula.domain.RepeatSummary
import de.jeanlucmakiola.clockula.domain.format.NextFireLabel
import de.jeanlucmakiola.clockula.ui.common.rememberAlarmTimeFormatter
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.Position
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * One alarm, as the canonical two-line grouped row: the time (with the label
 * beside it), the repeat summary and the next-fire line, and the switch.
 *
 * A disabled alarm is `dimmed` — the kit's own answer for "present but
 * switched off" — and the *next* alarm is marked with colour rather than size:
 * Expressive is not big or bold (M5 D7, D15).
 */
@Composable
internal fun AlarmRow(
    row: AlarmRowState,
    position: Position,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val formatTime = rememberAlarmTimeFormatter()
    val time = formatTime(row.time)
    val toggleDescription = stringResource(R.string.alarm_row_toggle, time)
    GroupedRow(
        title = rowTitle(time, row.label),
        summary = rowSummary(row),
        position = position,
        dimmed = !row.enabled,
        modifier = modifier,
        trailing = {
            Switch(
                checked = row.enabled,
                onCheckedChange = onToggle,
                // "Alarm at 07:00" — a bare switch announces neither which row
                // it belongs to nor what it does.
                modifier = Modifier.semantics { contentDescription = toggleDescription },
            )
        },
        onClick = onClick,
    )
}

@Composable
private fun rowTitle(time: String, label: String): AnnotatedString {
    val variant = MaterialTheme.colorScheme.onSurfaceVariant
    return buildAnnotatedString {
        append(time)
        if (label.isNotBlank()) {
            append("  ")
            withStyle(SpanStyle(color = variant)) { append(label) }
        }
    }
}

@Composable
private fun rowSummary(row: AlarmRowState): AnnotatedString {
    val primary = MaterialTheme.colorScheme.primary
    val repeat = repeatSummaryText(row.repeatDays)
    val next = nextFireClause(row)
    val skipping = stringResource(R.string.alarm_skipping_next)
    val separator = stringResource(R.string.alarm_summary_separator)
    return buildAnnotatedString {
        append(repeat)
        if (next != null) {
            append(separator)
            if (row.isNext) withStyle(SpanStyle(color = primary)) { append(next) } else append(next)
        }
        if (row.skippingNext) {
            append(separator)
            append(skipping)
        }
    }
}

/** Ringing and snoozed say so; anything else is the countdown, or nothing. */
@Composable
private fun nextFireClause(row: AlarmRowState): String? = when {
    row.ringing -> stringResource(R.string.alarm_next_ringing)
    row.snoozed -> nextFireText(row.nextFire)?.let { stringResource(R.string.alarm_next_snoozed, it) }
    else -> nextFireText(row.nextFire)
}

@Composable
internal fun nextFireText(label: NextFireLabel): String? = when (label) {
    NextFireLabel.NotScheduled -> null
    NextFireLabel.Imminent -> stringResource(R.string.alarm_next_imminent)
    is NextFireLabel.InMinutes ->
        pluralStringResource(R.plurals.alarm_next_in_minutes, label.minutes, label.minutes)
    // A whole hour or a whole day reads as one unit: "in 1h", not "in 1h 0m".
    is NextFireLabel.InHoursMinutes -> if (label.minutes == 0) {
        stringResource(R.string.alarm_next_in_hours, label.hours)
    } else {
        stringResource(R.string.alarm_next_in_hours_minutes, label.hours, label.minutes)
    }
    is NextFireLabel.InDaysHours -> if (label.hours == 0) {
        stringResource(R.string.alarm_next_in_days, label.days)
    } else {
        stringResource(R.string.alarm_next_in_days_hours, label.days, label.hours)
    }
}

@Composable
internal fun repeatSummaryText(repeatDays: RepeatDays): String {
    val locale = rememberLocale()
    return when (val summary = RepeatDaysSummary.of(repeatDays, rememberWeekStart())) {
        RepeatSummary.Once -> stringResource(R.string.alarm_repeat_once)
        RepeatSummary.EveryDay -> stringResource(R.string.alarm_repeat_every_day)
        RepeatSummary.Weekdays -> stringResource(R.string.alarm_repeat_weekdays)
        RepeatSummary.Weekends -> stringResource(R.string.alarm_repeat_weekends)
        is RepeatSummary.SomeDays -> summary.days.joinToString(", ") {
            it.getDisplayName(TextStyle.SHORT, locale)
        }
    }
}

/** The locale's own first day of week, re-read with the configuration. */
@Composable
internal fun rememberWeekStart(): DayOfWeek {
    val locale = rememberLocale()
    return remember(locale) { WeekFields.of(locale).firstDayOfWeek }
}

@Composable
private fun rememberLocale(): Locale {
    // Keyed on the configuration, so a language change re-reads both the
    // locale's day names and where its week begins.
    val configuration = LocalConfiguration.current
    return remember(configuration) { Locale.getDefault() }
}
