package de.jeanlucmakiola.clockula.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.timer.TimerPresets
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.OptionPicker
import de.jeanlucmakiola.floret.components.Position
import kotlin.time.Duration

/** What a new timer starts with: its sound and its length. */
@Composable
internal fun TimerDefaultsScreen(
    state: SettingsUiState.Loaded,
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    var showDuration by rememberSaveable { mutableStateOf(false) }

    CollapsingScaffold(title = stringResource(R.string.settings_section_timers), onBack = onBack) {
        SettingsHint(stringResource(R.string.settings_timer_defaults_hint))
        Spacer(Modifier.height(8.dp))

        GroupedRow(
            title = stringResource(R.string.editor_ringtone),
            summary = ringtoneSummary(state.defaults.timerRingtoneUri),
            position = Position.Top,
            onClick = { viewModel.onOpenRingtonePicker(DefaultRingtoneKind.TIMER) },
        )
        GroupedRow(
            title = stringResource(R.string.settings_timer_duration),
            summary = durationMinutesText(state.defaults.timerDuration),
            position = Position.Bottom,
            onClick = { showDuration = true },
        )
    }

    if (showDuration) {
        OptionPicker(
            title = stringResource(R.string.settings_timer_duration),
            options = TimerPresets.BUILT_IN,
            selected = state.defaults.timerDuration,
            label = { durationMinutesText(it) },
            onSelect = viewModel::onTimerDurationChanged,
            onDismiss = { showDuration = false },
        )
    }
}

@Composable
private fun durationMinutesText(duration: Duration): String {
    val minutes = duration.inWholeMinutes.toInt()
    return pluralStringResource(R.plurals.settings_duration_minutes, minutes, minutes)
}
