package de.jeanlucmakiola.clockula.ui.alarms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.ui.common.rememberAlarmTimeFormatter
import de.jeanlucmakiola.floret.components.OptionCard

/**
 * "Which alarm?" — an M3 basic dialog with Floret option cards. Tapping a card **is** the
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
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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
    OptionCard(
        label = time,
        supportingText = listOfNotNull(row.label.takeIf { it.isNotBlank() }, repeat).joinToString(" · "),
        onClick = onClick,
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
    )
}
