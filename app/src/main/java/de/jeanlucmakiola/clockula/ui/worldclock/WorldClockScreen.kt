package de.jeanlucmakiola.clockula.ui.worldclock

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.ui.shell.EmptyTabScreen

/** A top-level tab: its title bar and its empty state. The zone list is M8's. */
@Composable
fun WorldClockScreen(modifier: Modifier = Modifier) {
    EmptyTabScreen(
        title = stringResource(R.string.tab_world_clock),
        message = stringResource(R.string.world_clocks_empty),
        modifier = modifier,
    )
}
