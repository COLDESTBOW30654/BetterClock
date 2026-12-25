package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.domain.timer.TimerDurationEntry
import de.jeanlucmakiola.clockula.domain.timer.TimerInput
import de.jeanlucmakiola.clockula.domain.timer.TimerPresets
import de.jeanlucmakiola.clockula.ui.common.MiuixDurationWheelDialog
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * "Type a duration" as a dialog, in the way Settings › Timers says (#31):
 * the setup panel's keypad over the same pure state machine (D23), or hours,
 * minutes and seconds typed on the device keyboard ([TimerFieldsInput]). For
 * adding a timer with the fields, the timer editor's length, and the
 * quick-timer widget's custom duration. Starts empty each time it opens; what
 * is typed is saveable, so an open dialog keeps it across a rotation.
 *
 * [confirmLabel]'s button stays disabled until the entry is in [accepts]'s
 * range, and [rangeHint] says why once something has been typed — as the
 * setup screen's readout does.
 */
@Composable
internal fun TimerDurationDialog(
    title: String,
    onConfirm: (Duration) -> Unit,
    onDismiss: () -> Unit,
    accepts: (Duration) -> Boolean = { it in TimerPresets.MIN..TimerPresets.MAX },
    rangeHint: String = stringResource(R.string.timers_setup_range_hint),
    confirmLabel: String = stringResource(R.string.action_ok),
    input: TimerInput? = rememberTimerInput(),
) {
    // Nothing until the setting is read, rather than the wrong input for a frame.
    if (input == null) return
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixDurationWheelDialog(
            title = title,
            initialHours = 0,
            initialMinutes = 5,
            initialSeconds = 0,
            confirmLabel = confirmLabel,
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = { h, m, s ->
                val picked = h.hours + m.minutes + s.seconds
                if (accepts(picked)) onConfirm(picked)
            },
            onDismiss = onDismiss,
        )
        return
    }
    var digits by rememberSaveable { mutableStateOf("") }
    var hours by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var minutes by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var seconds by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val entry = TimerDurationEntry(digits)
    val fields = input == TimerInput.FIELDS
    val duration = if (fields) fieldsDuration(hours, minutes, seconds) else entry.duration
    val typed = if (fields) duration > Duration.ZERO else !entry.isEmpty
    val valid = accepts(duration)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (fields) {
                    TimerFieldsInput(
                        hours = hours,
                        minutes = minutes,
                        seconds = seconds,
                        onHoursChange = { hours = it },
                        onMinutesChange = { minutes = it },
                        onSecondsChange = { seconds = it },
                        onDone = { if (valid) onConfirm(duration) },
                    )
                } else {
                    TimerDurationReadout(entry = entry)
                }
                if (typed && !valid) {
                    Text(
                        text = rangeHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                if (!fields) {
                    Spacer(Modifier.height(16.dp))
                    TimerKeypad(
                        onDigit = { digits = entry.plusDigit(it).digits },
                        onDoubleZero = { digits = entry.plusDoubleZero().digits },
                        onBackspace = { digits = entry.backspace().digits },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(duration) }, enabled = valid) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
