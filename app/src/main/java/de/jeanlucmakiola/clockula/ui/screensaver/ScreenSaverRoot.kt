package de.jeanlucmakiola.clockula.ui.screensaver

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.ui.theme.ScreenSaverTheme
import de.jeanlucmakiola.floret.prefs.Appearance

/**
 * What both hosts set as their content: [source]'s state in the screen
 * saver's theme. Collected with the host's lifecycle, so a stopped dream or
 * a backgrounded activity stops waking for the minute as well.
 *
 * [onNightModeChanged] hands the night-mode choice back to the host, which
 * owns the window and so the display's brightness.
 */
@Composable
internal fun ScreenSaverRoot(source: ScreenSaverSource, onNightModeChanged: (Boolean) -> Unit) {
    val appearance by source.appearance.collectAsStateWithLifecycle(initialValue = Appearance())
    val state by remember(source) { source.state() }.collectAsStateWithLifecycle(initialValue = null)
    val nightMode = state?.settings?.nightMode ?: false
    LaunchedEffect(nightMode) { onNightModeChanged(nightMode) }

    ScreenSaverTheme(nightMode = nightMode, dynamicColor = appearance.dynamicColor) {
        // Black until the first state lands, rather than a frame of anything else.
        state?.let { ScreenSaverContent(it) }
            ?: Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
    }
}
