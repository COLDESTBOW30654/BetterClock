package de.jeanlucmakiola.clockula.ui.alarms

import android.text.format.DateFormat
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.MiuixTimeWheelDialog
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle

/**
 * The canonical M3 time picker, hosted in its own dialog: a keypad to type a
 * time and the dial behind the mode toggle, both over the device's own
 * 12/24-hour setting so the control matches every other clock on the phone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlarmTimePickerDialog(
    initial: TimeOfDay,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixTimeWheelDialog(
            title = stringResource(R.string.editor_title),
            initialHour = initial.hour,
            initialMinute = initial.minute,
            is24Hour = is24Hour,
            confirmLabel = stringResource(R.string.action_ok),
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        )
        return
    }
    val state = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = is24Hour,
    )
    // A boolean rather than the value-class mode itself, so it survives process
    // death without a Saver of its own.
    var typing by rememberSaveable { mutableStateOf(true) }
    val displayMode = if (typing) TimePickerDisplayMode.Input else TimePickerDisplayMode.Picker

    TimePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour, state.minute) }) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
        title = { TimePickerDialogDefaults.Title(displayMode = displayMode) },
        modeToggleButton = {
            TimePickerDialogDefaults.DisplayModeToggle(
                onDisplayModeChange = { typing = !typing },
                displayMode = displayMode,
            )
        },
    ) {
        if (typing) TimeInput(state = state) else TimePicker(state = state)
    }
}
