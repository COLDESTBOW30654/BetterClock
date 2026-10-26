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
import de.jeanlucmakiola.clockula.domain.alarm.VolumeButtonAction
import de.jeanlucmakiola.clockula.ui.alarms.DismissChallengePicker
import de.jeanlucmakiola.clockula.ui.alarms.SnoozeLengthPicker
import de.jeanlucmakiola.clockula.ui.alarms.SnoozeLimitPicker
import de.jeanlucmakiola.clockula.ui.alarms.VibratePicker
import de.jeanlucmakiola.clockula.ui.alarms.VolumeRampPicker
import de.jeanlucmakiola.clockula.ui.alarms.challengeText
import de.jeanlucmakiola.clockula.ui.alarms.snoozeLimitText
import de.jeanlucmakiola.clockula.ui.alarms.snoozeMinutesText
import de.jeanlucmakiola.clockula.ui.alarms.vibrateText
import de.jeanlucmakiola.clockula.ui.alarms.volumeRampText
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.OptionPicker
import de.jeanlucmakiola.floret.components.Position

/** Which of the alarm-default pickers is open. Mirrors [de.jeanlucmakiola.clockula.ui.alarms.AlarmEditorScreen]'s shape. */
private enum class OpenAlarmPicker { VIBRATE, VOLUME_RAMP, SNOOZE_LENGTH, SNOOZE_LIMIT, CHALLENGE, SILENCE_AFTER, VOLUME_BUTTONS }

/**
 * What every new alarm starts with: how it sounds, how it snoozes, and how it
 * is dismissed; then how long any alarm rings, which no alarm overrides (#17).
 * The ringtone picker itself is ViewModel state, drawn by the hub.
 */
@Composable
internal fun AlarmDefaultsScreen(
    state: SettingsUiState.Loaded,
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val defaults = state.defaults
    var openPicker by rememberSaveable { mutableStateOf<OpenAlarmPicker?>(null) }

    CollapsingScaffold(title = stringResource(R.string.settings_section_alarms), onBack = onBack) {
        SettingsHint(stringResource(R.string.settings_alarm_defaults_hint))
        Spacer(Modifier.height(8.dp))

        GroupedRow(
            title = stringResource(R.string.editor_ringtone),
            summary = ringtoneSummary(defaults.alarmRingtoneUri),
            position = Position.Top,
            onClick = { viewModel.onOpenRingtonePicker(DefaultRingtoneKind.ALARM) },
        )
        GroupedRow(
            title = stringResource(R.string.editor_vibrate),
            summary = vibrateText(defaults.vibrate),
            position = Position.Middle,
            onClick = { openPicker = OpenAlarmPicker.VIBRATE },
        )
        GroupedRow(
            title = stringResource(R.string.editor_volume_ramp),
            summary = volumeRampText(defaults.volumeRampSeconds),
            position = Position.Bottom,
            onClick = { openPicker = OpenAlarmPicker.VOLUME_RAMP },
        )

        Spacer(Modifier.height(24.dp))
        GroupedRow(
            title = stringResource(R.string.editor_snooze_length),
            summary = snoozeMinutesText(defaults.snoozeMinutes),
            position = Position.Top,
            onClick = { openPicker = OpenAlarmPicker.SNOOZE_LENGTH },
        )
        GroupedRow(
            title = stringResource(R.string.editor_snooze_limit),
            summary = snoozeLimitText(defaults.snoozeLimit),
            position = Position.Bottom,
            onClick = { openPicker = OpenAlarmPicker.SNOOZE_LIMIT },
        )

        Spacer(Modifier.height(24.dp))
        GroupedRow(
            title = stringResource(R.string.editor_dismiss_challenge),
            summary = challengeText(defaults.dismissChallenge),
            position = Position.Alone,
            onClick = { openPicker = OpenAlarmPicker.CHALLENGE },
        )

        // Its own group with its own hint: unlike everything above, this one is
        // not a default an alarm can change in its editor.
        Spacer(Modifier.height(24.dp))
        GroupedRow(
            title = stringResource(R.string.settings_silence_after),
            summary = silenceAfterText(defaults.alarmSilenceAfterMinutes),
            position = Position.Alone,
            onClick = { openPicker = OpenAlarmPicker.SILENCE_AFTER },
        )
        SettingsHint(stringResource(R.string.settings_alarm_silence_after_hint))
        Spacer(Modifier.height(24.dp))
        GroupedRow(
            title = stringResource(R.string.settings_volume_buttons),
            summary = volumeButtonsText(defaults.volumeButtons),
            position = Position.Alone,
            onClick = { openPicker = OpenAlarmPicker.VOLUME_BUTTONS },
        )
        SettingsHint(stringResource(R.string.settings_volume_buttons_hint))
    }

    when (openPicker) {
        null -> Unit
        OpenAlarmPicker.VIBRATE -> VibratePicker(
            stored = defaults.vibrate,
            default = defaults.vibrate,
            includeAppDefault = false,
            onSelect = { viewModel.onVibrateChanged(it ?: defaults.vibrate) },
            onDismiss = { openPicker = null },
        )
        OpenAlarmPicker.VOLUME_RAMP -> VolumeRampPicker(
            stored = defaults.volumeRampSeconds,
            default = defaults.volumeRampSeconds,
            includeAppDefault = false,
            onSelect = { viewModel.onVolumeRampChanged(it ?: defaults.volumeRampSeconds) },
            onDismiss = { openPicker = null },
        )
        OpenAlarmPicker.SNOOZE_LENGTH -> SnoozeLengthPicker(
            stored = defaults.snoozeMinutes,
            default = defaults.snoozeMinutes,
            includeAppDefault = false,
            onSelect = { viewModel.onSnoozeMinutesChanged(it ?: defaults.snoozeMinutes) },
            onDismiss = { openPicker = null },
        )
        OpenAlarmPicker.SNOOZE_LIMIT -> SnoozeLimitPicker(
            stored = defaults.snoozeLimit,
            default = defaults.snoozeLimit,
            includeAppDefault = false,
            onSelect = { viewModel.onSnoozeLimitChanged(it ?: defaults.snoozeLimit) },
            onDismiss = { openPicker = null },
        )
        OpenAlarmPicker.CHALLENGE -> DismissChallengePicker(
            stored = defaults.dismissChallenge,
            default = defaults.dismissChallenge,
            includeAppDefault = false,
            onSelect = { viewModel.onDismissChallengeChanged(it ?: defaults.dismissChallenge) },
            onDismiss = { openPicker = null },
        )
        OpenAlarmPicker.SILENCE_AFTER -> SilenceAfterPicker(
            selected = defaults.alarmSilenceAfterMinutes,
            onSelect = { viewModel.onAlarmSilenceAfterChanged(it) },
            onDismiss = { openPicker = null },
        )
        OpenAlarmPicker.VOLUME_BUTTONS -> OptionPicker(
            title = stringResource(R.string.settings_volume_buttons),
            options = VolumeButtonAction.entries,
            selected = defaults.volumeButtons,
            label = { volumeButtonsText(it) },
            onSelect = viewModel::onVolumeButtonsChanged,
            onDismiss = { openPicker = null },
        )
    }
}

@Composable
private fun volumeButtonsText(action: VolumeButtonAction): String = stringResource(
    when (action) {
        VolumeButtonAction.CONTROL_VOLUME -> R.string.volume_buttons_control_volume
        VolumeButtonAction.SNOOZE -> R.string.volume_buttons_snooze
        VolumeButtonAction.DISMISS -> R.string.volume_buttons_dismiss
        VolumeButtonAction.NOTHING -> R.string.volume_buttons_nothing
    },
)
