package de.jeanlucmakiola.clockula.ui.alarms

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.ui.shell.EmptyTabScreen

/** A top-level tab: its title bar and its empty state. The alarm list is M5's. */
@Composable
fun AlarmsScreen(modifier: Modifier = Modifier) {
    EmptyTabScreen(
        title = stringResource(R.string.tab_alarms),
        message = stringResource(R.string.alarms_empty),
        modifier = modifier,
    )
}
