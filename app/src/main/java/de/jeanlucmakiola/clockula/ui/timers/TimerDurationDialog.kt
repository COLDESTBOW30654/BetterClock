package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.timer.TimerDurationEntry
import de.jeanlucmakiola.clockula.domain.timer.TimerPresets
import kotlin.time.Duration

/**
 * "Type a duration" as a dialog: the setup panel's keypad over the same pure
 * state machine (D23), for the timer editor's length and the quick-timer
 * widget's custom duration. Starts empty each time it opens; the typed digits
 * are saveable, so an open dialog keeps them across a rotation.
 *
 * OK stays disabled until the entry is in [accepts]'s range, and [rangeHint]
 * says why once something has been typed — as the setup screen's readout does.
 */
@Composable
internal fun TimerDurationDialog(
    title: String,
    onConfirm: (Duration) -> Unit,
    onDismiss: () -> Unit,
    accepts: (Duration) -> Boolean = { it in TimerPresets.MIN..TimerPresets.MAX },
    rangeHint: String = stringResource(R.string.timers_setup_range_hint),
) {
    var digits by rememberSaveable { mutableStateOf("") }
    val entry = TimerDurationEntry(digits)
    val valid = accepts(entry.duration)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TimerDurationReadout(entry = entry)
                if (!entry.isEmpty && !valid) {
                    Text(
                        text = rangeHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(16.dp))
                TimerKeypad(
                    onDigit = { digits = entry.plusDigit(it).digits },
                    onDoubleZero = { digits = entry.plusDoubleZero().digits },
                    onBackspace = { digits = entry.backspace().digits },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(entry.duration) }, enabled = valid) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
