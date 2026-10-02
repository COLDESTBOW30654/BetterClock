package de.jeanlucmakiola.clockula.ui.settings

import android.os.Build
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.OptionPicker
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.prefs.ThemeMode

/** How the app looks: the theme and wallpaper colours. */
@Composable
internal fun AppearanceScreen(
    state: SettingsUiState.Loaded,
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val dynamicColorAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    var showTheme by rememberSaveable { mutableStateOf(false) }

    CollapsingScaffold(title = stringResource(R.string.settings_section_appearance), onBack = onBack) {
        GroupedRow(
            title = stringResource(R.string.settings_theme),
            summary = themeModeLabel(state.appearance.themeMode),
            position = Position.Top,
            onClick = { showTheme = true },
        )
        GroupedRow(
            title = stringResource(R.string.settings_dynamic_color),
            summary = if (dynamicColorAvailable) {
                stringResource(R.string.settings_dynamic_color_hint)
            } else {
                stringResource(R.string.settings_dynamic_color_unavailable)
            },
            position = Position.Bottom,
            trailing = {
                Switch(
                    checked = state.appearance.dynamicColor && dynamicColorAvailable,
                    onCheckedChange = viewModel::onDynamicColorChanged,
                    enabled = dynamicColorAvailable,
                )
            },
            onClick = if (dynamicColorAvailable) {
                { viewModel.onDynamicColorChanged(!state.appearance.dynamicColor) }
            } else {
                null
            },
        )
    }

    if (showTheme) {
        OptionPicker(
            title = stringResource(R.string.settings_theme),
            options = ThemeMode.entries.toList(),
            selected = state.appearance.themeMode,
            label = { themeModeLabel(it) },
            onSelect = viewModel::onThemeModeSelected,
            onDismiss = { showTheme = false },
        )
    }
}

@Composable
private fun themeModeLabel(mode: ThemeMode): String = stringResource(
    when (mode) {
        ThemeMode.SYSTEM -> R.string.settings_theme_system
        ThemeMode.LIGHT -> R.string.settings_theme_light
        ThemeMode.DARK -> R.string.settings_theme_dark
    },
)
