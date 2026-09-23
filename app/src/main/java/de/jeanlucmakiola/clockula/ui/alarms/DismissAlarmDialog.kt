package de.jeanlucmakiola.clockula.ui.alarms

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.ui.common.rememberAlarmTimeFormatter

/**
 * "Which alarm?" — an M3 basic dialog with a list. Tapping a row **is** the
 * answer; the one action button is Cancel (M9 D13).
 *
 * The canonical component for "pick one of a short list, or cancel": not a
 * full-screen dialog, which is for a whole task, and not a bottom sheet, which
 * is a surface rather than a question. It takes `AlertDialog`'s M3 defaults —
 * `surfaceContainerHigh`, the extra-large corner, tonal elevation 3 — with no
 * overrides and no literal colour.
 */
@Composable
internal fun DismissAlarmDialog(
    rows: List<AlarmRowState>,
    onDismissAlarm: (Long) -> Unit,
    onCancel: () -> Unit,
) {
    val formatTime = rememberAlarmTimeFormatter()
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.interop_dismiss_title)) },
        text = {
            // A dialog's own body does not scroll, and a search can name more
            // alarms than fit on a short screen.
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                rows.forEach { row ->
                    DismissAlarmRow(
                        row = row,
                        time = formatTime(row.time),
                        onClick = { onDismissAlarm(row.id) },
                    )
                }
            }
        },
        // M3 puts a lone action in the confirm slot. There is no "select then
        // confirm": a tap on a row is the answer, the same rule M4 applied to
        // the dismiss challenge.
        confirmButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun DismissAlarmRow(
    row: AlarmRowState,
    time: String,
    onClick: () -> Unit,
) {
    val repeat = repeatSummaryText(row.repeatDays)
    val spoken = if (row.label.isBlank()) time else "$time, ${row.label}"
    val description = stringResource(R.string.interop_dismiss_row_description, spoken)
    ListItem(
        headlineContent = { Text(time) },
        overlineContent = { Text(repeat) },
        supportingContent = row.label.takeIf { it.isNotBlank() }?.let { label -> { Text(label) } },
        // A `ListItem`'s default container is `surface`, which sits *lower* than
        // the dialog's own `surfaceContainerHigh` and would draw a visible
        // lighter block per row. `Color.Transparent` is the absence of a colour,
        // not a literal one.
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .clickable(onClick = onClick)
            // One node per row, saying what it is and what tapping it does;
            // the 48dp target comes free with `ListItem`.
            .semantics(mergeDescendants = true) { contentDescription = description },
    )
}
