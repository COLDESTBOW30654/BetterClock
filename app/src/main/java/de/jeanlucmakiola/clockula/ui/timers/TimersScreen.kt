package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.ui.shell.EmptyTabScreen

/** A top-level tab: its title bar and its empty state. Creating a timer is M6's. */
@Composable
fun TimersScreen(modifier: Modifier = Modifier) {
    EmptyTabScreen(
        title = stringResource(R.string.tab_timers),
        message = stringResource(R.string.timers_empty),
        modifier = modifier,
    )
}
