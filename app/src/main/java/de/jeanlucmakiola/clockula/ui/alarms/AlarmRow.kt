package de.jeanlucmakiola.clockula.ui.alarms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.RepeatDaysSummary
import de.jeanlucmakiola.clockula.domain.RepeatSummary
import de.jeanlucmakiola.clockula.domain.WeekStartPref
import de.jeanlucmakiola.clockula.domain.format.NextFireLabel
import de.jeanlucmakiola.clockula.domain.resolveFirstDay
import de.jeanlucmakiola.clockula.ui.common.SwipeToDelete
import de.jeanlucmakiola.clockula.ui.common.rememberAlarmTimeFormatter
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedSurface
import de.jeanlucmakiola.floret.components.Position
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/**
 * A standalone alarm card. The time and switch share the first line, leaving
 * room below for the label and schedule without squeezing either beside the time.
 *
 * Swiping it towards the end edge deletes it, and so does the card's "Delete"
 * custom action, which is the same verb for a screen reader or switch access,
 * where a swipe is not to be had. The list's chip offers the Undo. Neither
 * is offered while the alarm rings: the card leads to the ring screen then, and
 * a swipe must not become a way round its dismiss challenge.
 */
@Composable
internal fun AlarmRow(
    row: AlarmRowState,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onDismissComing: () -> Unit = {},
) {
    val formatTime = rememberAlarmTimeFormatter()
    val time = formatTime(row.time)
    val toggleDescription = stringResource(R.string.alarm_row_toggle, time)
    val deleteAction = stringResource(R.string.action_delete)
    val textColor = if (row.enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    val supportingColor = if (row.enabled) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
    }
    SwipeToDelete(
        onDelete = onDelete,
        shape = RoundedCornerShape(SwipeBackgroundCorner),
        modifier = modifier.padding(horizontal = GroupedListInset),
        enabled = !row.ringing,
    ) {
        GroupedSurface(
            position = Position.Alone,
            modifier = Modifier.semantics {
                if (!row.ringing) {
                    customActions = listOf(
                        CustomAccessibilityAction(deleteAction) {
                            onDelete()
                            true
                        },
                    )
                }
            },
            onClick = onClick,
            color = if (row.enabled) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = time,
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // Keep the switch live and fully visible even when the alarm is off.
                    Switch(
                        checked = row.enabled,
                        onCheckedChange = onToggle,
                        // "Alarm at 07:00" — a bare switch announces neither which row
                        // it belongs to nor what it does.
                        modifier = Modifier.semantics { contentDescription = toggleDescription },
                    )
                }
                if (row.label.isNotBlank()) {
                    Text(
                        text = row.label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = rowSummary(row),
                    style = MaterialTheme.typography.bodyMedium,
                    color = supportingColor,
                )
                // Inside the upcoming notification's window, its Dismiss is here
                // too, for whoever opens the app instead (#16).
                if (row.enabled && row.dismissibleFireAt != null) {
                    val dismissDescription = stringResource(R.string.alarm_row_dismiss_upcoming, time)
                    AssistChip(
                        onClick = onDismissComing,
                        label = { Text(stringResource(R.string.alarm_action_dismiss)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.AlarmOff,
                                contentDescription = null,
                                modifier = Modifier.size(AssistChipDefaults.IconSize),
                            )
                        },
                        // "Dismiss the alarm at 07:00": the bare word names neither
                        // the row nor that it is the coming ring, not this one.
                        modifier = Modifier.semantics { contentDescription = dismissDescription },
                    )
                }
            }
        }
    }
}

/** The card's resting corner, so the red behind a swipe has the card's outline. */
private val SwipeBackgroundCorner = 22.dp

@Composable
private fun rowSummary(row: AlarmRowState): AnnotatedString {
    val primary = MaterialTheme.colorScheme.primary
    val schedule = scheduleSummaryText(row)
    val next = nextFireClause(row)
    val skipping = stringResource(R.string.alarm_skipping_next)
    val separator = stringResource(R.string.alarm_summary_separator)
    return buildAnnotatedString {
        append(schedule)
        if (next != null) {
            append(separator)
            if (row.enabled && row.isNext) {
                withStyle(SpanStyle(color = primary)) { append(next) }
            } else {
                append(next)
            }
        }
        if (row.skippingNext) {
            append(separator)
            append(skipping)
        }
    }
}

/**
 * When the alarm rings, in words: the repeat days — or the date that takes
 * "Once"'s place — and the pause. Shared by the list and the dismiss chooser,
 * so two one-shots at the same time can still be told apart.
 */
@Composable
internal fun scheduleSummaryText(row: AlarmRowState): String {
    val repeat = row.scheduledDate
        ?.let { stringResource(R.string.alarm_scheduled_for, scheduledDateText(it)) }
        ?: repeatSummaryText(row.repeatDays)
    val paused = row.pause?.let { pausedText(it, row.pauseBegun) } ?: return repeat
    return repeat + stringResource(R.string.alarm_summary_separator) + paused
}

/**
 * "Paused Oct 26 – 28" while the pause is still ahead, "Paused through Wed,
 * Oct 28" once it has begun: by then its start is history. "Through", not
 * "until", because the last day is itself paused; and the last day rather than
 * the day after, which for a weekday alarm need not be a day it rings.
 */
@Composable
private fun pausedText(pause: PauseRange, begun: Boolean): String =
    if (!begun) {
        stringResource(R.string.alarm_paused_dates, pauseRangeText(pause))
    } else {
        stringResource(R.string.alarm_paused_through, scheduledDateText(pause.end))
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

/**
 * The stored "Week starts on" choice (#30), provided once by `MainActivity` for
 * every screen that lays out a week. Auto outside it, as in a preview.
 */
internal val LocalWeekStart: ProvidableCompositionLocal<WeekStartPref> =
    compositionLocalOf { WeekStartPref.Auto }

/** The chosen first day of week, or the locale's own, re-read with the configuration. */
@Composable
internal fun rememberWeekStart(): DayOfWeek {
    val locale = rememberLocale()
    val weekStart = LocalWeekStart.current
    return remember(locale, weekStart) { weekStart.resolveFirstDay(locale) }
}

@Composable
private fun rememberLocale(): Locale {
    // Keyed on the configuration, so a language change re-reads both the
    // locale's day names and where its week begins.
    val configuration = LocalConfiguration.current
    return remember(configuration) { Locale.getDefault() }
}
