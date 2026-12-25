package de.jeanlucmakiola.clockula.ui.worldclock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.domain.worldclock.DayLabel
import de.jeanlucmakiola.clockula.domain.worldclock.OffsetLabel
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIcon
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.common.MiuixHorizontalInset
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.miuixTabularSubtitleStyle
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedSurface
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.identity.byDensity
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalTime

/**
 * One city inside a `GroupedSurface` at an 80dp row height (64dp in the
 * compact density) — a bespoke
 * `Row` rather than a `GroupedRow`, for the same reason M7's `LapRow` is:
 * `ListItem` imposes its own minimum and would fight the
 * reorderable column's fixed pitch, and the row already needs a drag handle in
 * the leading slot (D14).
 *
 * A drag-only reorder is inaccessible — TalkBack cannot press-and-drag and
 * neither can a keyboard — so the row carries **Move up**, **Move down** and
 * **Remove** as custom accessibility actions alongside the handle (D13).
 *
 * A row whose zone the device's tzdata no longer knows shows no time, no
 * offset and no day: it is kept and shown as broken, never rewritten into
 * something the app invented.
 */
@Composable
internal fun WorldClockRow(
    row: WorldClockRowState,
    position: Position,
    formatTime: (LocalTime) -> String,
    formatSpokenTime: (LocalTime) -> String,
    timeStyle: RowTimeStyle,
    dragHandle: Modifier,
    isDragging: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val summary = summaryFor(row)
    val time = row.time?.let(formatTime)
    // One sentence for TalkBack, in the order the row is read aloud in. A row
    // whose zone is gone has no time, and its summary already *is* the
    // unknown-zone sentence, so naming it twice would be a stutter. Spoken to
    // the minute even with seconds on: a description that changed every
    // second would be re-announced every second while the row had focus.
    val spokenTime = row.time?.let(formatSpokenTime)
    val description = if (spokenTime != null) {
        stringResource(R.string.world_clock_row_description, row.name, spokenTime, summary)
    } else {
        stringResource(R.string.world_clock_row_description_unknown, row.name, summary)
    }
    val moveUpLabel = stringResource(R.string.world_clock_row_move_up)
    val moveDownLabel = stringResource(R.string.world_clock_row_move_down)
    val removeLabel = stringResource(R.string.world_clock_row_remove)
    // Remembered, so a row that ticks every second keeps equal actions and its
    // semantics only change when what TalkBack would say changes.
    val actions = remember(moveUpLabel, moveDownLabel, removeLabel, onMoveUp, onMoveDown, onRemove) {
        listOf(
            CustomAccessibilityAction(moveUpLabel) {
                onMoveUp()
                true
            },
            CustomAccessibilityAction(moveDownLabel) {
                onMoveDown()
                true
            },
            CustomAccessibilityAction(removeLabel) {
                onRemove()
                true
            },
        )
    }

    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val inset = if (isMiuix) MiuixHorizontalInset else GroupedListInset
    if (isMiuix) {
        MiuixCard(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = inset, vertical = 2.dp),
            cornerRadius = MiuixCardDefaults.CornerRadius,
            colors = MiuixCardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
            onLongPress = onRemove,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(start = 12.dp, end = 20.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = description
                        customActions = actions
                    },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AdaptiveIcon(
                    imageVector = AppIcons.dragHandle(),
                    contentDescription = stringResource(R.string.world_clock_row_drag, row.name),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = dragHandle.size(24.dp),
                )
                RowText(
                    name = row.name,
                    summary = summary,
                    time = time,
                    timeStyle = timeStyle,
                    timeColor = if (isDragging) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.onSurface
                    },
                )
            }
        }
        return
    }
    GroupedSurface(
        position = position,
        gapBelow = false,
        onLongClick = onRemove,
        modifier = modifier.padding(horizontal = GroupedListInset),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(start = 12.dp, end = 20.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = description
                    customActions = actions
                },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = AppIcons.dragHandle(),
                contentDescription = stringResource(R.string.world_clock_row_drag, row.name),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = dragHandle.size(24.dp),
            )
            RowText(
                name = row.name,
                summary = summary,
                time = time,
                timeStyle = timeStyle,
                timeColor = if (isDragging) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
}

/** How a row draws its time; the same for every row, so the screen builds it once. */
@Immutable
internal data class RowTimeStyle(val style: TextStyle, val maxWidth: Dp) {
    val capped: Boolean get() = maxWidth != Dp.Infinity
}

private const val FitMargin = 0.95f

/**
 * The least the time may take: wide enough for "12:59:59 PM" at the default
 * scale. On a wider window the cap grows with it, to [SecondsMaxShare] of the
 * window, so a larger font scale is honoured wherever there is room for it.
 */
private val SecondsMinCap = 168.dp

private const val SecondsMaxShare = 0.45f

/**
 * Wide times in every format: a two-digit hour, eights, and each day period,
 * since a locale's AM marker can be wider than its PM one.
 */
private val WidestSamples: List<LocalTime> = listOf(LocalTime.of(10, 58, 58), LocalTime.of(22, 58, 58))

/**
 * Without seconds, the row's time exactly as it always was: `headlineMedium`,
 * bold, uncapped. With seconds, a size down, and shrunk further only if the
 * widest sample would not fit the cap, so at a large font scale the
 * time cannot take the whole row and leave the city no width at all.
 * Measured once per format, style and density, never per tick: the digits are
 * tabular, so no time is wider than the samples.
 */
@Composable
internal fun rememberRowTimeStyle(showSeconds: Boolean, formatTime: (LocalTime) -> String): RowTimeStyle {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val base = if (isMiuix) {
        miuixTabularSubtitleStyle()
    } else if (showSeconds) {
        MaterialTheme.typography.headlineSmall
    } else {
        MaterialTheme.typography.headlineMedium
    }
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val windowWidth = LocalConfiguration.current.screenWidthDp.dp
    val maxWidth = maxOf(SecondsMinCap, windowWidth * SecondsMaxShare)
    return remember(showSeconds, base, formatTime, density, measurer, maxWidth) {
        val style = base.copy(fontWeight = FontWeight.Bold)
        if (!showSeconds) return@remember RowTimeStyle(style, Dp.Infinity)
        val width = WidestSamples.maxOf { sample ->
            measurer.measure(formatTime(sample), style, maxLines = 1, softWrap = false).size.width
        }
        val cap = with(density) { maxWidth.toPx() }
        // Through px and back, not by scaling the sp value: from Android 14
        // large font scales are non-linear, so sp and px are not proportional.
        val fitted = if (width <= cap) {
            style
        } else {
            // A few percent spare: hinted glyph advances do not scale exactly.
            style.copy(fontSize = with(density) { (style.fontSize.toPx() * FitMargin * cap / width).toSp() })
        }
        RowTimeStyle(fitted, maxWidth)
    }
}

/**
 * The automatic local clock (#24): the device's own zone while it is somewhere
 * the time differs from home. Drawn like a city row but outside the reorderable
 * column, with a location glyph where the drag handle would be and no actions
 * at all — it is not stored, so there is nothing to move or remove, and it goes
 * away by itself once the device is back on home time.
 */
@Composable
internal fun LocalClockRow(
    row: WorldClockRowState,
    formatTime: (LocalTime) -> String,
    formatSpokenTime: (LocalTime) -> String,
    timeStyle: RowTimeStyle,
    modifier: Modifier = Modifier,
) {
    // "Local time · 7 hours ahead": the label is what tells it apart from a
    // saved city, so it leads the summary rather than hiding in a glyph.
    // `LocalClock` only offers a zone the device lists, so the time is there;
    // the pinned row's fallback keeps TalkBack from reading an empty slot if
    // that changes.
    PinnedClockRow(
        icon = AppIcons.location(),
        name = row.name,
        summary = stringResource(R.string.world_clock_summary, stringResource(R.string.world_clock_local), summaryFor(row)),
        time = row.time,
        formatTime = formatTime,
        formatSpokenTime = formatSpokenTime,
        timeStyle = timeStyle,
        modifier = modifier,
    )
}

/**
 * Home as a row, for the compact home clock (#29): drawn as the local row is,
 * with a home glyph, and with home's long zone name in the summary where the
 * face would caption it. Home is not stored in the list either, so it has
 * nothing to move or remove.
 */
@Composable
internal fun HomeClockRow(
    home: HomeFaceState,
    formatTime: (LocalTime) -> String,
    formatSpokenTime: (LocalTime) -> String,
    timeStyle: RowTimeStyle,
    modifier: Modifier = Modifier,
) {
    val homeLabel = stringResource(R.string.world_clock_home)
    PinnedClockRow(
        icon = AppIcons.home(),
        name = home.city,
        summary = home.zoneName?.let { stringResource(R.string.world_clock_summary, homeLabel, it) } ?: homeLabel,
        time = home.time,
        formatTime = formatTime,
        formatSpokenTime = formatSpokenTime,
        timeStyle = timeStyle,
        modifier = modifier,
    )
}

/**
 * A row outside the reorderable column: a glyph where the drag handle would
 * be, no actions, and a summary allowed two lines — a label is prepended to
 * it, and on a phone the day ("Tomorrow") or the zone name is what an
 * ellipsis would otherwise eat. Spoken to the minute, as a saved row is.
 */
@Composable
private fun PinnedClockRow(
    icon: ImageVector,
    name: String,
    summary: String,
    time: LocalTime?,
    formatTime: (LocalTime) -> String,
    formatSpokenTime: (LocalTime) -> String,
    timeStyle: RowTimeStyle,
    modifier: Modifier = Modifier,
) {
    val spokenTime = time?.let(formatSpokenTime)
    val description = if (spokenTime != null) {
        stringResource(R.string.world_clock_row_description, name, spokenTime, summary)
    } else {
        stringResource(R.string.world_clock_row_description_unknown, name, summary)
    }

    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    if (isMiuix) {
        MiuixCard(
            modifier = modifier.fillMaxWidth().padding(horizontal = MiuixHorizontalInset),
            cornerRadius = MiuixCardDefaults.CornerRadius,
            colors = MiuixCardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = byDensity(80.dp, 64.dp))
                    .padding(start = 12.dp, end = 20.dp, top = byDensity(8.dp, 4.dp), bottom = byDensity(8.dp, 4.dp))
                    .semantics(mergeDescendants = true) { contentDescription = description },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AdaptiveIcon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                RowText(
                    name = name,
                    summary = summary,
                    time = time?.let(formatTime),
                    timeStyle = timeStyle,
                    timeColor = MiuixTheme.colorScheme.onSurface,
                    summaryMaxLines = 2,
                )
            }
        }
        return
    }
    GroupedSurface(
        position = Position.Alone,
        modifier = modifier.padding(horizontal = GroupedListInset),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = byDensity(80.dp, 64.dp))
                .padding(start = 12.dp, end = 20.dp, top = byDensity(8.dp, 4.dp), bottom = byDensity(8.dp, 4.dp))
                .semantics(mergeDescendants = true) { contentDescription = description },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            RowText(name = name, summary = summary, time = time?.let(formatTime), timeStyle = timeStyle, summaryMaxLines = 2)
        }
    }
}

/** The name over the summary, then the time: what a saved row and a pinned row share. */
@Composable
private fun RowScope.RowText(
    name: String,
    summary: String,
    time: String?,
    timeStyle: RowTimeStyle,
    timeColor: Color = MaterialTheme.colorScheme.onSurface,
    summaryMaxLines: Int = 1,
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    Column(modifier = Modifier.weight(1f)) {
        AdaptiveText(
            text = name,
            style = if (isMiuix) MiuixTheme.textStyles.body1 else MaterialTheme.typography.bodyLarge,
            color = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        AdaptiveText(
            text = summary,
            style = if (isMiuix) MiuixTheme.textStyles.footnote1 else MaterialTheme.typography.bodySmall,
            color = if (isMiuix) {
                MiuixTheme.colorScheme.onSurfaceVariantSummary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = summaryMaxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (time != null) {
        AdaptiveText(
            text = time,
            style = timeStyle.style,
            maxLines = if (timeStyle.capped) 1 else Int.MAX_VALUE,
            softWrap = !timeStyle.capped,
            overflow = if (timeStyle.capped) TextOverflow.Ellipsis else TextOverflow.Clip,
            modifier = Modifier
                .widthIn(max = timeStyle.maxWidth)
                .clearAndSetSemantics {},
            color = timeColor,
        )
    }
}

/**
 * The offset, and the day only when it differs: "Same time as home" stands
 * alone, and "Today" after it would be a sentence saying nothing twice.
 */
@Composable
private fun summaryFor(row: WorldClockRowState): String {
    val offset = row.offset ?: return stringResource(R.string.world_clock_unknown_zone)
    val offsetText = when (offset) {
        OffsetLabel.Same -> stringResource(R.string.world_clock_offset_same)
        is OffsetLabel.Ahead -> stringResource(R.string.world_clock_ahead, magnitudeOf(offset.hours, offset.minutes))
        is OffsetLabel.Behind -> stringResource(R.string.world_clock_behind, magnitudeOf(offset.hours, offset.minutes))
    }
    val day = row.day ?: DayLabel.TODAY
    if (day == DayLabel.TODAY) return offsetText
    return stringResource(R.string.world_clock_summary, offsetText, dayLabel(day))
}

/** Hours and minutes as words, so Kathmandu reads "4 hours 45 minutes", not "285". */
@Composable
private fun magnitudeOf(hours: Int, minutes: Int): String {
    val hourText = pluralStringResource(R.plurals.world_clock_hours, hours, hours)
    val minuteText = pluralStringResource(R.plurals.world_clock_minutes, minutes, minutes)
    return when {
        minutes == 0 -> hourText
        hours == 0 -> minuteText
        else -> stringResource(R.string.world_clock_hours_minutes, hourText, minuteText)
    }
}

@Composable
private fun dayLabel(day: DayLabel): String = when (day) {
    DayLabel.YESTERDAY -> stringResource(R.string.world_clock_day_yesterday)
    DayLabel.TODAY -> stringResource(R.string.world_clock_day_today)
    DayLabel.TOMORROW -> stringResource(R.string.world_clock_day_tomorrow)
}
