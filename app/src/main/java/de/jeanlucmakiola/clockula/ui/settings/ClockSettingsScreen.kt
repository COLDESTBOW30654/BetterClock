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
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.ui.screensaver.ScreenSaverSettingsSection
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.Position

/**
 * The clock tab's settings: the home zone, whether home is a face or a row,
 * whether the tab shows seconds and the automatic local clock. Then the day the
 * week starts on, which, like the home zone, is a matter of where you live
 * (#30). Then the screen saver's: it is a clock face, and the settings Android's
 * own screen saver screen opens are the same rows. The zone picker itself is
 * ViewModel state, drawn by the hub.
 */
@Composable
internal fun ClockSettingsScreen(
    state: SettingsUiState.Loaded,
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    visible: Boolean,
) {
    var showWeekStart by rememberSaveable { mutableStateOf(false) }

    CollapsingScaffold(
        title = stringResource(R.string.settings_section_clock),
        onBack = onBack,
        predictiveBack = true,
        visible = visible,
    ) {
        SettingsHint(stringResource(R.string.settings_clock_hint))
        Spacer(Modifier.height(8.dp))

        GroupedRow(
            title = stringResource(R.string.settings_home_zone),
            summary = state.defaults.homeZoneId ?: stringResource(R.string.zone_picker_device_zone),
            position = Position.Top,
            onClick = viewModel::onOpenHomeZonePicker,
        )
        GroupedRow(
            title = stringResource(R.string.settings_compact_home_clock),
            summary = stringResource(R.string.settings_compact_home_clock_hint),
            position = Position.Middle,
            trailing = {
                Switch(
                    checked = state.compactHomeClock,
                    onCheckedChange = viewModel::onCompactHomeClockChanged,
                )
            },
            onClick = { viewModel.onCompactHomeClockChanged(!state.compactHomeClock) },
        )
        GroupedRow(
            title = stringResource(R.string.settings_world_clock_seconds),
            summary = stringResource(R.string.settings_world_clock_seconds_hint),
            position = Position.Middle,
            trailing = {
                Switch(
                    checked = state.worldClockSeconds,
                    onCheckedChange = viewModel::onWorldClockSecondsChanged,
                )
            },
            onClick = { viewModel.onWorldClockSecondsChanged(!state.worldClockSeconds) },
        )
        // Home that follows the device is always local time, so the row this
        // switches can never appear. The switch stays live (the choice is
        // remembered for when a home is set) and the hint says why it is idle.
        val followsDevice = state.defaults.homeZoneId == null
        val automaticLocalClock = state.defaults.automaticLocalClock
        GroupedRow(
            title = stringResource(R.string.settings_automatic_local_clock),
            summary = stringResource(
                if (followsDevice) {
                    R.string.settings_automatic_local_clock_needs_home
                } else {
                    R.string.settings_automatic_local_clock_hint
                },
            ),
            position = Position.Bottom,
            dimmed = followsDevice,
            trailing = {
                Switch(
                    checked = automaticLocalClock,
                    onCheckedChange = viewModel::onAutomaticLocalClockChanged,
                )
            },
            onClick = { viewModel.onAutomaticLocalClockChanged(!automaticLocalClock) },
        )

        Spacer(Modifier.height(24.dp))
        GroupedRow(
            title = stringResource(R.string.settings_week_start),
            summary = weekStartSummary(state.weekStart),
            position = Position.Alone,
            onClick = { showWeekStart = true },
        )

        ScreenSaverSettingsSection(inApp = true)
    }

    if (showWeekStart) {
        WeekStartPicker(
            selected = state.weekStart,
            onSelect = viewModel::onWeekStartChanged,
            onDismiss = { showWeekStart = false },
        )
    }
}
