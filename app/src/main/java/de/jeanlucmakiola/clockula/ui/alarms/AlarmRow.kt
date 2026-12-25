package de.jeanlucmakiola.clockula.ui.alarms

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.kyant.shapes.Capsule
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.RepeatDaysSummary
import de.jeanlucmakiola.clockula.domain.RepeatSummary
import de.jeanlucmakiola.clockula.domain.format.NextFireLabel
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.common.MiuixHorizontalInset
import de.jeanlucmakiola.clockula.ui.common.SwipeToDelete
import de.jeanlucmakiola.clockula.ui.common.rememberAlarmTimeFormatter
import de.jeanlucmakiola.clockula.ui.common.rememberLocale
import de.jeanlucmakiola.clockula.ui.common.rememberWeekStart
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.miuixAlarmTimeStyle
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedSurface
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.identity.byDensity
import androidx.compose.foundation.background
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.Switch as MiuixSwitch
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.format.TextStyle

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
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val formatTime = rememberAlarmTimeFormatter()
    val time = formatTime(row.time)
    val toggleDescription = stringResource(R.string.alarm_row_toggle, time)
    val deleteAction = stringResource(R.string.action_delete)
    val textColor = if (isMiuix) {
        if (row.enabled) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    } else {
        if (row.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    val supportingColor = if (isMiuix) {
        if (row.enabled) {
            MiuixTheme.colorScheme.onSurfaceVariantSummary
        } else {
            MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.45f)
        }
    } else {
        if (row.enabled) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        }
    }
    val horizontalInset = if (isMiuix) MiuixHorizontalInset else GroupedListInset
    val swipeCorner = if (isMiuix) MiuixCardDefaults.CornerRadius else SwipeBackgroundCorner
    SwipeToDelete(
        onDelete = onDelete,
        shape = RoundedCornerShape(swipeCorner),
        modifier = modifier.padding(horizontal = horizontalInset),
        enabled = !row.ringing,
    ) {
        if (isMiuix) {
            MiuixCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        if (!row.ringing) {
                            customActions = listOf(
                                CustomAccessibilityAction(deleteAction) {
                                    onDelete()
                                    true
                                },
                            )
                        }
                    },
                cornerRadius = MiuixCardDefaults.CornerRadius,
                colors = MiuixCardDefaults.defaultColors(
                    color = if (row.enabled) {
                        MiuixTheme.colorScheme.surfaceContainer
                    } else {
                        MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f)
                    },
                ),
                onClick = onClick,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = byDensity(16.dp, 12.dp)),
                    verticalArrangement = Arrangement.spacedBy(byDensity(6.dp, 4.dp)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MiuixText(
                            text = time,
                            style = miuixAlarmTimeStyle(),
                            color = textColor,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        MiuixSwitch(
                            checked = row.enabled,
                            onCheckedChange = onToggle,
                            modifier = Modifier.semantics { contentDescription = toggleDescription },
                        )
                    }
                    if (row.label.isNotBlank()) {
                        MiuixText(
                            text = row.label,
                            style = MiuixTheme.textStyles.body1,
                            fontWeight = FontWeight.Medium,
                            color = textColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    MiuixText(
                        text = rowSummary(row),
                        style = MiuixTheme.textStyles.body2,
                        color = supportingColor,
                    )
                    GlobalRuleRowBadges(row = row, formatTime = formatTime, isMiuix = true)
                    if (row.enabled && row.dismissibleFireAt != null) {
                        val dismissDescription = stringResource(R.string.alarm_row_dismiss_upcoming, time)
                        Row(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .clip(Capsule())
                                .background(MiuixTheme.colorScheme.secondaryContainer, Capsule())
                                .clickable(onClick = onDismissComing)
                                .semantics { contentDescription = dismissDescription }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MiuixIcon(
                                imageVector = AppIcons.alarmOff(),
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp),
                            )
                            MiuixText(
                                text = stringResource(R.string.alarm_action_dismiss),
                                style = MiuixTheme.textStyles.footnote1,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }
        } else {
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
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = byDensity(20.dp, 12.dp)),
                    verticalArrangement = Arrangement.spacedBy(byDensity(8.dp, 4.dp)),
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
                        Switch(
                            checked = row.enabled,
                            onCheckedChange = onToggle,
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
                    GlobalRuleRowBadges(row = row, formatTime = formatTime, isMiuix = false)
                    if (row.enabled && row.dismissibleFireAt != null) {
                        val dismissDescription = stringResource(R.string.alarm_row_dismiss_upcoming, time)
                        AssistChip(
                            onClick = onDismissComing,
                            label = { Text(stringResource(R.string.alarm_action_dismiss)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = AppIcons.alarmOff(),
                                    contentDescription = null,
                                    modifier = Modifier.size(AssistChipDefaults.IconSize),
                                )
                            },
                            modifier = Modifier.semantics { contentDescription = dismissDescription },
                        )
                    }
                }
            }
        }
    }
}

/** The card's resting corner, so the red behind a swipe has the card's outline. */
private val SwipeBackgroundCorner = 22.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GlobalRuleRowBadges(
    row: AlarmRowState,
    formatTime: (TimeOfDay) -> String,
    isMiuix: Boolean,
) {
    val hasShift = row.globalShiftMinutes != 0
    val hasMuted = row.globalMuted
    val disabledBy = row.disabledByGlobalRule
    val matched = row.matchedGlobalRules
    if (!hasShift && !hasMuted && disabledBy == null && matched.isEmpty()) return

    val chipBg = if (isMiuix) {
        MiuixTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val chipFg = if (isMiuix) {
        MiuixTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    val warnBg = if (isMiuix) {
        MiuixTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val warnFg = if (isMiuix) {
        MiuixTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    FlowRow(
        modifier = Modifier.padding(top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (hasShift) {
            val origMinutes = row.time.hour * 60 + row.time.minute
            val shiftedMinutes = Math.floorMod(origMinutes + row.globalShiftMinutes, 24 * 60)
            val shifted = TimeOfDay(shiftedMinutes / 60, shiftedMinutes % 60)
            RuleBadgeChip(
                text = stringResource(R.string.alarm_badge_shifted, formatTime(row.time), formatTime(shifted)),
                bg = chipBg,
                fg = chipFg,
                isMiuix = isMiuix,
            )
        }
        if (hasMuted) {
            RuleBadgeChip(
                text = stringResource(R.string.alarm_badge_global_muted),
                bg = chipBg,
                fg = chipFg,
                isMiuix = isMiuix,
            )
        }
        if (disabledBy != null) {
            RuleBadgeChip(
                text = stringResource(R.string.alarm_badge_disabled_by_rule, disabledBy),
                bg = warnBg,
                fg = warnFg,
                isMiuix = isMiuix,
            )
        } else if (matched.isNotEmpty()) {
            RuleBadgeChip(
                text = stringResource(R.string.alarm_badge_matched_rules, matched.joinToString(" / ")),
                bg = chipBg,
                fg = chipFg,
                isMiuix = isMiuix,
            )
        }
    }
}

@Composable
private fun RuleBadgeChip(
    text: String,
    bg: androidx.compose.ui.graphics.Color,
    fg: androidx.compose.ui.graphics.Color,
    isMiuix: Boolean,
) {
    Row(
        modifier = Modifier
            .clip(Capsule())
            .background(bg, Capsule())
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isMiuix) {
            MiuixText(
                text = text,
                style = MiuixTheme.textStyles.footnote2,
                fontWeight = FontWeight.Medium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun rowSummary(row: AlarmRowState): AnnotatedString {
    val primary = if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primary
    }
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
        ?: repeatRuleSummaryText(row.repeatRule)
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
