package de.jeanlucmakiola.clockula.ui.stopwatch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.ui.shell.LocalLivePillInset
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.positionOf
import de.jeanlucmakiola.floret.identity.animateItemMotion
import kotlin.time.Duration

/**
 * The Stopwatch tab: a fixed readout with its controls, over a lap list that
 * runs **newest first** (D10). The interesting lap is the one that just
 * happened, and a growing list must not push it off screen — which is Google
 * Clock's order, the reference `PLAN.md` §11 names.
 *
 * Nothing on this screen is remembered: the run lives in DataStore and the laps
 * in Room, so a recreation costs the tab nothing at all.
 */
@Composable
fun StopwatchScreen(
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: StopwatchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pillInset = LocalLivePillInset.current
    val loaded = state as? StopwatchUiState.Loaded
    val laps = loaded?.laps.orEmpty()
    val lapListState = rememberLazyListState()

    // A new lap is prepended. LazyColumn otherwise keeps the old first visible
    // key anchored and leaves the new in-progress row above the viewport.
    LaunchedEffect(laps.firstOrNull()?.index) {
        if (laps.isNotEmpty()) lapListState.scrollToItem(0)
    }

    CollapsingScaffold(
        title = stringResource(R.string.tab_stopwatch),
        modifier = modifier,
        scrollable = false,
        actions = {
            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = stringResource(R.string.settings_title),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StopwatchReadoutPanel(
                // Before the first emission there is nothing to show but a
                // stopwatch standing at zero — which is what an idle one is.
                mode = loaded?.mode ?: StopwatchState.IDLE,
                elapsed = loaded?.elapsed ?: Duration.ZERO,
                hasLaps = laps.isNotEmpty(),
                canLap = loaded?.canLap == true,
                onStart = viewModel::onStart,
                onPause = viewModel::onPause,
                onLap = viewModel::onLap,
                onReset = viewModel::onReset,
                modifier = Modifier.padding(top = 8.dp),
            )

            // No lap recorded ⇒ no list at all: the in-progress row's split and
            // its total would both equal the hero figure (D11).
            if (laps.isEmpty()) {
                Spacer(Modifier.height(pillInset))
            } else {
                LapColumnHeader()
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    state = lapListState,
                    contentPadding = PaddingValues(
                        bottom = StopwatchDefaults.ListBottomPadding + pillInset,
                    ),
                ) {
                    itemsIndexed(laps, key = { _, row -> row.index }) { index, row ->
                        LapRow(
                            row = row,
                            position = positionOf(index, laps.size),
                            modifier = animateItemMotion(),
                        )
                    }
                }
            }
        }
    }
}
