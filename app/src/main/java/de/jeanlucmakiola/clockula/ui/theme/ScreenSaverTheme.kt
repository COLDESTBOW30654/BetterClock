package de.jeanlucmakiola.clockula.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * The screen saver's theme: always Clockula's dark scheme — wallpaper colours
 * when [dynamicColor] — over true black, because the screen saver runs in a
 * dark room more often than not and black pixels on an OLED panel are off.
 *
 * [nightMode] dims every role the face draws with towards black, so the
 * faces keep their usual tokens (the analog face is the world clock's own
 * `WorldClockFace`) and simply come out very dim. The window's brightness is
 * turned down by the host as well; the two together are what makes the
 * night mode readable without lighting the room.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ScreenSaverTheme(
    nightMode: Boolean,
    dynamicColor: Boolean,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    ClockulaTheme(darkTheme = true, dynamicColor = dynamicColor, reduceMotion = reduceMotion) {
        val base = MaterialTheme.colorScheme
        val scheme = remember(base, nightMode) { base.forScreenSaver(nightMode) }
        MaterialExpressiveTheme(
            colorScheme = scheme,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes,
            motionScheme = MaterialTheme.motionScheme,
            content = content,
        )
    }
}

/** How much of each role survives night mode: enough to read across a dark bedroom, little enough not to light it. */
private const val NIGHT_LEVEL = 0.32f

private fun ColorScheme.forScreenSaver(nightMode: Boolean): ColorScheme {
    val black = copy(background = Color.Black, surface = Color.Black)
    if (!nightMode) return black
    fun Color.dim(): Color = lerp(Color.Black, this, NIGHT_LEVEL)
    return black.copy(
        primary = primary.dim(),
        onSurface = onSurface.dim(),
        onSurfaceVariant = onSurfaceVariant.dim(),
        // The analog face's dial and marks.
        secondaryContainer = secondaryContainer.dim(),
        onSecondaryContainer = onSecondaryContainer.dim(),
    )
}
