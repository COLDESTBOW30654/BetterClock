package de.jeanlucmakiola.clockula.ui.shell

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector

/** The navigation item's icon, filled when selected and outlined when not. */
@Composable
internal fun ClockulaDestination.icon(selected: Boolean): ImageVector = when (this) {
    // The hourglass is the countdown and the stopwatch face is the count-up:
    // two clocks that would otherwise wear the same glyph in the same bar.
    ClockulaDestination.ALARMS -> if (selected) Icons.Rounded.Alarm else Icons.Outlined.Alarm
    ClockulaDestination.TIMERS ->
        if (selected) Icons.Rounded.HourglassEmpty else Icons.Outlined.HourglassEmpty
    ClockulaDestination.STOPWATCH -> if (selected) Icons.Rounded.Timer else Icons.Outlined.Timer
    ClockulaDestination.WORLD_CLOCK -> if (selected) Icons.Rounded.Public else Icons.Outlined.Public
}
