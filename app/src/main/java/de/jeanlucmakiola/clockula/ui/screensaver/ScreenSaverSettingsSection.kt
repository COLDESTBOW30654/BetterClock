package de.jeanlucmakiola.clockula.ui.screensaver

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverStyle
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.GroupedSectionHeader
import de.jeanlucmakiola.floret.components.OptionPicker
import de.jeanlucmakiola.floret.components.Position

/**
 * The screen saver's settings as a run of grouped rows: its style, night
 * mode, and a way to see it now. [inApp] — Settings → Clock — puts them
 * under their own header, and adds a last row into Android's own screen
 * saver settings, where Clockula is chosen and its start condition set; the
 * system's settings screen opens this one, so there both are left out.
 * Nothing is drawn, header included, until the settings have been read.
 */
@Composable
internal fun ScreenSaverSettingsSection(
    inApp: Boolean,
    viewModel: ScreenSaverSettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.state.collectAsStateWithLifecycle()
    val current = settings ?: return
    val context = LocalContext.current
    var showStyle by rememberSaveable { mutableStateOf(false) }

    if (inApp) {
        Spacer(Modifier.height(16.dp))
        GroupedSectionHeader(stringResource(R.string.screen_saver_title))
    }

    GroupedRow(
        title = stringResource(R.string.screen_saver_style),
        summary = styleLabel(current.style),
        position = Position.Top,
        onClick = { showStyle = true },
    )
    GroupedRow(
        title = stringResource(R.string.screen_saver_night_mode),
        summary = stringResource(R.string.screen_saver_night_mode_hint),
        position = Position.Middle,
        trailing = { Switch(checked = current.nightMode, onCheckedChange = viewModel::onNightModeChanged) },
        onClick = { viewModel.onNightModeChanged(!current.nightMode) },
    )
    GroupedRow(
        title = stringResource(R.string.screen_saver_preview),
        position = if (inApp) Position.Middle else Position.Bottom,
        onClick = { openScreenSaver(context) },
    )
    if (inApp) {
        GroupedRow(
            title = stringResource(R.string.screen_saver_system_settings),
            summary = stringResource(R.string.screen_saver_system_settings_hint),
            position = Position.Bottom,
            onClick = { openSystemScreenSaverSettings(context) },
        )
    }

    if (showStyle) {
        OptionPicker(
            title = stringResource(R.string.screen_saver_style),
            options = ScreenSaverStyle.entries.toList(),
            selected = current.style,
            label = { styleLabel(it) },
            onSelect = viewModel::onStyleSelected,
            onDismiss = { showStyle = false },
        )
    }
}

@Composable
private fun styleLabel(style: ScreenSaverStyle): String = stringResource(
    when (style) {
        ScreenSaverStyle.DIGITAL -> R.string.screen_saver_style_digital
        ScreenSaverStyle.ANALOG -> R.string.screen_saver_style_analog
    },
)

/** The app's own full-screen screen saver ([ScreenSaverActivity]). */
internal fun openScreenSaver(context: Context) {
    context.startActivity(Intent(context, ScreenSaverActivity::class.java))
}

/** Android's screen saver settings. Some builds leave the screen out; then the row does nothing rather than crash. */
private fun openSystemScreenSaverSettings(context: Context) {
    runCatching { context.startActivity(Intent(Settings.ACTION_DREAM_SETTINGS)) }
}
