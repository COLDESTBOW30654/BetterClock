package de.jeanlucmakiola.clockula.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.timer.TimerInput
import de.jeanlucmakiola.clockula.ui.alarms.VolumeRampPicker
import de.jeanlucmakiola.clockula.ui.alarms.vibrateText
import de.jeanlucmakiola.clockula.ui.alarms.volumeRampText
import de.jeanlucmakiola.clockula.ui.common.AdaptiveChoiceRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveHint
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSectionHeader
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSubScaffold
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSwitchRow
import de.jeanlucmakiola.floret.components.Position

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

    AdaptiveSubScaffold(
        title = stringResource(R.string.settings_section_timers),
        onBack = onBack,
        predictiveBack = true,
        visible = visible,
    ) {
        AdaptiveHint(stringResource(R.string.settings_timer_defaults_hint))
        Spacer(Modifier.height(8.dp))

        AdaptiveGroupCard {
            AdaptiveRow(
                title = stringResource(R.string.editor_ringtone),
                summary = ringtoneSummary(defaults.timerRingtoneUri),
                position = Position.Top,
                showArrow = true,
                onClick = { viewModel.onOpenRingtonePicker(DefaultRingtoneKind.TIMER) },
            )
            AdaptiveSwitchRow(
                title = stringResource(R.string.editor_vibrate),
                summary = if (defaults.timerVibrate) {
                    vibrateText(on = true)
                } else {
                    stringResource(R.string.settings_timer_vibrate_off)
                },
                checked = defaults.timerVibrate,
                onCheckedChange = viewModel::onTimerVibrateChanged,
                position = Position.Middle,
            )
            AdaptiveRow(
                title = stringResource(R.string.editor_volume_ramp),
                summary = volumeRampText(defaults.timerVolumeRampSeconds),
                position = Position.Bottom,
                showArrow = true,
                onClick = { showRampPicker = true },
            )
        }

        Spacer(Modifier.height(16.dp))
        AdaptiveGroupCard {
            AdaptiveRow(
                title = stringResource(R.string.settings_silence_after),
                summary = silenceAfterText(defaults.timerSilenceAfterMinutes),
                position = Position.Alone,
                showArrow = true,
                onClick = { silenceAfterOpen = true },
            )
        }
        AdaptiveHint(stringResource(R.string.settings_timer_silence_after_hint))

        Spacer(Modifier.height(12.dp))
        AdaptiveSectionHeader(stringResource(R.string.settings_timer_input))
        AdaptiveChoiceRow(
            options = TimerInput.entries,
            selected = state.timerInput,
            label = { timerInputLabel(it) },
            onSelect = viewModel::onTimerInputSelected,
        )
        AdaptiveHint(stringResource(R.string.settings_timer_input_hint))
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
