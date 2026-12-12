package de.jeanlucmakiola.clockula.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.timer.TimerInput
import de.jeanlucmakiola.clockula.ui.alarms.VolumeRampPicker
import de.jeanlucmakiola.clockula.ui.alarms.vibrateText
import de.jeanlucmakiola.clockula.ui.alarms.volumeRampText
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.ConnectedChoiceRow
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.GroupedSectionHeader
import de.jeanlucmakiola.floret.components.Position

/**
 * How timers ring: the sound a new timer starts with, and the vibration and
 * gradual volume every timer rings with. The latter two are the timers' own,
 * not the alarms' (#22). Then how long any timer sounds (#17). The ringtone
 * picker itself is ViewModel state, drawn by the hub.
 */
@Composable
internal fun TimerDefaultsScreen(
    state: SettingsUiState.Loaded,
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    visible: Boolean,
) {
    val defaults = state.defaults
    var showRampPicker by rememberSaveable { mutableStateOf(false) }
    var silenceAfterOpen by rememberSaveable { mutableStateOf(false) }

    CollapsingScaffold(
        title = stringResource(R.string.settings_section_timers),
        onBack = onBack,
        predictiveBack = true,
        visible = visible,
    ) {
        SettingsHint(stringResource(R.string.settings_timer_defaults_hint))
        Spacer(Modifier.height(8.dp))

        GroupedRow(
            title = stringResource(R.string.editor_ringtone),
            summary = ringtoneSummary(defaults.timerRingtoneUri),
            position = Position.Top,
            onClick = { viewModel.onOpenRingtonePicker(DefaultRingtoneKind.TIMER) },
        )
        // A switch, not the alarm screen's picker: there is no per-timer
        // override for it to pick "app default" against. Off, the summary says
        // what the ring does with Silent and vibration both off: vibrates anyway.
        GroupedRow(
            title = stringResource(R.string.editor_vibrate),
            // The switch below is display-only, so the row carries its role and state.
            modifier = Modifier.semantics {
                role = Role.Switch
                toggleableState = ToggleableState(defaults.timerVibrate)
            },
            summary = if (defaults.timerVibrate) {
                vibrateText(on = true)
            } else {
                stringResource(R.string.settings_timer_vibrate_off)
            },
            position = Position.Middle,
            trailing = {
                // Display only: the row is the one control, so a screen reader
                // stops once, on a row announced as a switch.
                Switch(checked = defaults.timerVibrate, onCheckedChange = null)
            },
            onClick = { viewModel.onTimerVibrateChanged(!defaults.timerVibrate) },
        )
        GroupedRow(
            title = stringResource(R.string.editor_volume_ramp),
            summary = volumeRampText(defaults.timerVolumeRampSeconds),
            position = Position.Bottom,
            onClick = { showRampPicker = true },
        )

        Spacer(Modifier.height(24.dp))
        GroupedRow(
            title = stringResource(R.string.settings_silence_after),
            summary = silenceAfterText(defaults.timerSilenceAfterMinutes),
            position = Position.Alone,
            onClick = { silenceAfterOpen = true },
        )
        SettingsHint(stringResource(R.string.settings_timer_silence_after_hint))

        Spacer(Modifier.height(16.dp))
        GroupedSectionHeader(stringResource(R.string.settings_timer_input))
        ConnectedChoiceRow(
            options = TimerInput.entries,
            selected = state.timerInput,
            label = { timerInputLabel(it) },
            onSelect = viewModel::onTimerInputSelected,
        )
        SettingsHint(stringResource(R.string.settings_timer_input_hint))
    }

    if (showRampPicker) {
        VolumeRampPicker(
            stored = defaults.timerVolumeRampSeconds,
            default = defaults.timerVolumeRampSeconds,
            includeAppDefault = false,
            onSelect = { viewModel.onTimerVolumeRampChanged(it ?: defaults.timerVolumeRampSeconds) },
            onDismiss = { showRampPicker = false },
        )
    }

    if (silenceAfterOpen) {
        SilenceAfterPicker(
            selected = defaults.timerSilenceAfterMinutes,
            onSelect = { viewModel.onTimerSilenceAfterChanged(it) },
            onDismiss = { silenceAfterOpen = false },
        )
    }
}

@Composable
private fun timerInputLabel(input: TimerInput): String = stringResource(
    when (input) {
        TimerInput.KEYPAD -> R.string.settings_timer_input_keypad
        TimerInput.FIELDS -> R.string.settings_timer_input_fields
    },
)
