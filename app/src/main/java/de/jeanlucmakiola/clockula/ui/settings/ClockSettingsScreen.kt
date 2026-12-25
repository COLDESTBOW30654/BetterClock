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
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveHint
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSubScaffold
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSwitchRow
import de.jeanlucmakiola.floret.components.Position

@Composable
internal fun ClockSettingsScreen(
    state: SettingsUiState.Loaded,
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    visible: Boolean,
) {
    var showWeekStart by rememberSaveable { mutableStateOf(false) }

    AdaptiveSubScaffold(
        title = stringResource(R.string.settings_section_clock),
        onBack = onBack,
        predictiveBack = true,
        visible = visible,
    ) {
        AdaptiveHint(stringResource(R.string.settings_clock_hint))
        Spacer(Modifier.height(8.dp))

        val followsDevice = state.defaults.homeZoneId == null
        val automaticLocalClock = state.defaults.automaticLocalClock

        AdaptiveGroupCard {
            AdaptiveRow(
                title = stringResource(R.string.settings_home_zone),
                summary = state.defaults.homeZoneId ?: stringResource(R.string.zone_picker_device_zone),
                position = Position.Top,
                showArrow = true,
                onClick = viewModel::onOpenHomeZonePicker,
            )
            AdaptiveSwitchRow(
                title = stringResource(R.string.settings_compact_home_clock),
                summary = stringResource(R.string.settings_compact_home_clock_hint),
                checked = state.compactHomeClock,
                onCheckedChange = viewModel::onCompactHomeClockChanged,
                position = Position.Middle,
            )
            AdaptiveSwitchRow(
                title = stringResource(R.string.settings_world_clock_seconds),
                summary = stringResource(R.string.settings_world_clock_seconds_hint),
                checked = state.worldClockSeconds,
                onCheckedChange = viewModel::onWorldClockSecondsChanged,
                position = Position.Middle,
            )
            AdaptiveSwitchRow(
                title = stringResource(R.string.settings_automatic_local_clock),
                summary = stringResource(
                    if (followsDevice) {
                        R.string.settings_automatic_local_clock_needs_home
                    } else {
                        R.string.settings_automatic_local_clock_hint
                    },
                ),
                checked = automaticLocalClock,
                onCheckedChange = viewModel::onAutomaticLocalClockChanged,
                enabled = !followsDevice,
                position = Position.Bottom,
            )
        }

        Spacer(Modifier.height(16.dp))
        AdaptiveGroupCard {
            AdaptiveRow(
                title = stringResource(R.string.settings_week_start),
                summary = weekStartSummary(state.weekStart),
                position = Position.Alone,
                showArrow = true,
                onClick = { showWeekStart = true },
            )
        }
    }

    if (showWeekStart) {
        WeekStartPicker(
            selected = state.weekStart,
            onSelect = viewModel::onWeekStartChanged,
            onDismiss = { showWeekStart = false },
        )
    }
}
