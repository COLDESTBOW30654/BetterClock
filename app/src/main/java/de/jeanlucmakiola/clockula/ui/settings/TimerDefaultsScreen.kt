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
import de.jeanlucmakiola.clockula.ui.alarms.SilenceAfterPicker
import de.jeanlucmakiola.clockula.ui.alarms.silenceAfterText
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.Position

/** What a new timer starts with, its sound; then how long any timer sounds (#17). */
@Composable
internal fun TimerDefaultsScreen(
    state: SettingsUiState.Loaded,
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    var silenceAfterOpen by rememberSaveable { mutableStateOf(false) }

    CollapsingScaffold(title = stringResource(R.string.settings_section_timers), onBack = onBack) {
        SettingsHint(stringResource(R.string.settings_timer_sound_hint))
        Spacer(Modifier.height(8.dp))

        GroupedRow(
            title = stringResource(R.string.editor_ringtone),
            summary = ringtoneSummary(state.defaults.timerRingtoneUri),
            position = Position.Alone,
            onClick = { viewModel.onOpenRingtonePicker(DefaultRingtoneKind.TIMER) },
        )

        Spacer(Modifier.height(24.dp))
        GroupedRow(
            title = stringResource(R.string.settings_silence_after),
            summary = silenceAfterText(state.defaults.timerSilenceAfterMinutes),
            position = Position.Alone,
            onClick = { silenceAfterOpen = true },
        )
        SettingsHint(stringResource(R.string.settings_timer_silence_after_hint))
    }

    if (silenceAfterOpen) {
        SilenceAfterPicker(
            selected = state.defaults.timerSilenceAfterMinutes,
            onSelect = { viewModel.onTimerSilenceAfterChanged(it) },
            onDismiss = { silenceAfterOpen = false },
        )
    }
}
