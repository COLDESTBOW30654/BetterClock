package de.jeanlucmakiola.clockula.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.ui.screensaver.ScreenSaverSettingsSection
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.GroupedSectionHeader
import de.jeanlucmakiola.floret.components.Position

/**
 * The clock tab's settings, and the screen saver's: it is a clock face, and
 * the settings Android's own screen saver screen opens are the same rows.
 * The zone picker itself is ViewModel state, drawn by the hub.
 */
@Composable
internal fun ClockSettingsScreen(
    state: SettingsUiState.Loaded,
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    CollapsingScaffold(title = stringResource(R.string.settings_section_clock), onBack = onBack) {
        SettingsHint(stringResource(R.string.settings_clock_hint))
        Spacer(Modifier.height(8.dp))

        GroupedRow(
            title = stringResource(R.string.settings_home_zone),
            summary = state.defaults.homeZoneId ?: stringResource(R.string.zone_picker_device_zone),
            position = Position.Alone,
            onClick = viewModel::onOpenHomeZonePicker,
        )

        Spacer(Modifier.height(16.dp))
        GroupedSectionHeader(stringResource(R.string.screen_saver_title))
        ScreenSaverSettingsSection(inApp = true)
    }
}
