package de.jeanlucmakiola.clockula.ui.screensaver

import android.view.Window
import android.view.WindowManager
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

/** Near the bottom of the panel's range; not 0, which some panels take as "off". */
private const val NIGHT_BRIGHTNESS = 0.01f

/**
 * Both hosts' display brightness for [nightMode]: almost nothing at night,
 * the user's own otherwise. The same window setting for the dream and the
 * activity, so the system's screen saver is no brighter at night than the
 * one opened from the menu.
 */
internal fun Window.applyScreenSaverBrightness(nightMode: Boolean) {
    attributes = attributes.apply {
        screenBrightness = if (nightMode) NIGHT_BRIGHTNESS else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    }
}

/**
 * What both hosts set as their content: [source]'s state in the screen
 * saver's theme. Collected with the host's lifecycle, so a stopped dream or
 * a backgrounded activity stops waking for the minute as well.
 *
 * [onNightModeChanged] hands the night-mode choice back to the host, which
 * owns the window and so the display's brightness — only once it is known:
 * both hosts start dim, so a night-mode screen saver never lights a dark room
 * for the moment its settings take to load. Until the settings and the
 * appearance have both arrived the screen stays black, rather than showing a
 * frame in colours that are about to change.
 */
@Composable
internal fun ScreenSaverRoot(source: ScreenSaverSource, onNightModeChanged: (Boolean) -> Unit) {
    val appearance by source.appearance.collectAsStateWithLifecycle<Appearance?>(initialValue = null)
    val state by remember(source) { source.state() }.collectAsStateWithLifecycle(initialValue = null)
    val nightMode = state?.settings?.nightMode
    LaunchedEffect(nightMode) { nightMode?.let(onNightModeChanged) }

    ScreenSaverTheme(
        nightMode = nightMode ?: true,
        dynamicColor = appearance?.dynamicColor ?: false,
        // The drift jumps instead of crossfading under Reduce motion.
        reduceMotion = appearance?.reduceMotion ?: false,
    ) {
        val ready = state
        if (ready != null && appearance != null) {
            ScreenSaverContent(ready)
        } else {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        }
    }
}
