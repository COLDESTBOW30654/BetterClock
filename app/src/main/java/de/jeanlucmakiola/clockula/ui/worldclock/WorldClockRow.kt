package de.jeanlucmakiola.clockula.ui.worldclock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.worldclock.DayLabel
import de.jeanlucmakiola.clockula.domain.worldclock.OffsetLabel
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedSurface
import de.jeanlucmakiola.floret.components.Position
import java.time.LocalTime

/**
 * One city inside a `GroupedSurface` at an 80dp row height — a bespoke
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
    // unknown-zone sentence, so naming it twice would be a stutter.
    val description = if (time != null) {
        stringResource(R.string.world_clock_row_description, row.name, time, summary)
    } else {
        stringResource(R.string.world_clock_row_description_unknown, row.name, summary)
    }
    val actions = listOf(
        CustomAccessibilityAction(stringResource(R.string.world_clock_row_move_up)) {
            onMoveUp()
            true
        },
        CustomAccessibilityAction(stringResource(R.string.world_clock_row_move_down)) {
            onMoveDown()
            true
        },
        CustomAccessibilityAction(stringResource(R.string.world_clock_row_remove)) {
            onRemove()
            true
        },
    )

    GroupedSurface(
        position = position,
        // The column owns the pitch: a gap here would put every row half a
        // pixel out of step with the drag maths.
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
                    // Spoken as one sentence rather than as three merged child
                    // texts in child order — and it is the only place the
                    // unknown-zone fallback is announced at all.
                    contentDescription = description
                    customActions = actions
                },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.DragHandle,
                contentDescription = stringResource(R.string.world_clock_row_drag, row.name),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = dragHandle.size(24.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (time != null) {
                Text(
                    text = time,
                    // Tabular, because M7 made the headline role tabular
                    // app-wide: a column of times must not jitter as it ticks.
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isDragging) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
        }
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
    modifier: Modifier = Modifier,
) {
    // "Local time · 7 hours ahead": the label is what tells it apart from a
    // saved city, so it leads the summary rather than hiding in a glyph.
    val summary = stringResource(R.string.world_clock_summary, stringResource(R.string.world_clock_local), summaryFor(row))
    // Only built for a zone the device lists, so the time is always there.
    val time = row.time?.let(formatTime).orEmpty()
    val description = stringResource(R.string.world_clock_row_description, row.name, time, summary)

    GroupedSurface(
        position = Position.Alone,
        modifier = modifier.padding(horizontal = GroupedListInset),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 80.dp)
                .padding(start = 12.dp, end = 20.dp, top = 8.dp, bottom = 8.dp)
                .semantics(mergeDescendants = true) { contentDescription = description },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.NearMe,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = time,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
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
