package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.timer.TimerDurationEntry
import de.jeanlucmakiola.clockula.ui.shell.LocalLivePillInset
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.positionOf
import de.jeanlucmakiola.floret.identity.animateItemMotion
import kotlin.time.Duration

/**
 * The Timers tab: several timers at once, each with its own controls, and the
 * setup panel that starts a new one.
 *
 * On a **non-empty** list the FAB opens the panel as a `ModalBottomSheet`; on
 * an **empty** one the tab hosts the same panel inline, because that *is* the
 * empty state (D23). Deliberately not M5's create-then-navigate: an alarm is
 * live the moment it exists, so creating it first is honest, while a timer has
 * a natural commit point — "Start" — and a row created by an accidental FAB tap
 * would be litter.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimersScreen(
    onEditTimer: (Long) -> Unit,
    modifier: Modifier = Modifier,
    requestSetup: Boolean = false,
    onSetupRequestConsumed: () -> Unit = {},
    viewModel: TimersViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pillInset = LocalLivePillInset.current
    val addTimer = stringResource(R.string.timers_set_title)

    // Saveable, not remembered: the typed digits and the sheet's open flag then
    // survive rotation *and* process death, and the pure `TimerDurationEntry`
    // is derived from the saved digit string (D23).
    var digits by rememberSaveable { mutableStateOf("") }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    val entry = TimerDurationEntry(digits)
    val sheetState = rememberModalBottomSheetState()

    val loaded = state as? TimersUiState.Loaded
    val rows = loaded?.rows
    val presets = loaded?.presets.orEmpty()

    // `SET_TIMER` with no usable length asks for the setup panel (M9 D7). On an
    // empty list that panel is already inline and *is* the empty state, so the
    // sheet must not also open there.
    // Keyed on whether the list has *arrived and is empty*, never on the list
    // itself: `rows` is recomputed on every readout tick, so keying on it would
    // cancel and relaunch this effect once a second for the life of the tab.
    LaunchedEffect(requestSetup, rows?.isEmpty()) {
        val loadedRows = rows ?: return@LaunchedEffect
        if (!requestSetup) return@LaunchedEffect
        if (loadedRows.isNotEmpty()) sheetOpen = true
        onSetupRequestConsumed()
    }

    fun start() {
        viewModel.onStartNew(entry.duration)
        digits = ""
        sheetOpen = false
    }

    CollapsingScaffold(
        title = stringResource(R.string.tab_timers),
        modifier = modifier,
        scrollable = false,
        floatingActionButton = {
            // Only over a list: on an empty tab the panel is already on screen,
            // and a FAB that opens what is in front of you is noise.
            if (rows != null && rows.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { sheetOpen = true },
                    // The pill is bottom-centre and the FAB bottom-end, so on a
                    // narrow phone they would otherwise overlap (M5 D6).
                    modifier = Modifier.padding(bottom = pillInset),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = addTimer)
                }
            }
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = TimersDefaults.ListBottomPadding,
                bottom = TimersDefaults.ListBottomPadding + TimersDefaults.FabBand + pillInset,
            ),
        ) {
            if (rows != null && rows.isEmpty()) {
                item {
                    TimerSetupPanel(
                        entry = entry,
                        presets = presets,
                        onDigit = { digits = entry.plusDigit(it).digits },
                        onBackspace = { digits = entry.backspace().digits },
                        onPreset = { digits = digitsFor(it) },
                        onSavePreset = viewModel::onSavePreset,
                        onRemovePreset = viewModel::onRemovePreset,
                        onStart = ::start,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
            itemsIndexed(rows.orEmpty(), key = { _, row -> row.id }) { index, row ->
                TimerRow(
                    row = row,
                    position = positionOf(index, rows.orEmpty().size),
                    onOpen = { onEditTimer(row.id) },
                    onStart = { viewModel.onStart(row.id) },
                    onPause = { viewModel.onPause(row.id) },
                    onReset = { viewModel.onReset(row.id) },
                    onAddMinute = { viewModel.onAddMinute(row.id) },
                    // A timer that finishes stays where it is (D22); the motion
                    // is for a row arriving or leaving.
                    modifier = animateItemMotion(),
                )
            }
        }
    }

    if (sheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { sheetOpen = false },
            sheetState = sheetState,
        ) {
            TimerSetupPanel(
                entry = entry,
                presets = presets,
                onDigit = { digits = entry.plusDigit(it).digits },
                onBackspace = { digits = entry.backspace().digits },
                onPreset = { digits = digitsFor(it) },
                onSavePreset = viewModel::onSavePreset,
                onRemovePreset = viewModel::onRemovePreset,
                onStart = ::start,
                modifier = Modifier.padding(bottom = 24.dp),
            )
        }
    }
}

/**
 * A preset fills the readout as if it had been typed, so the keypad and the
 * chips share one state and a chip can still be corrected by hand.
 */
private fun digitsFor(duration: Duration): String {
    val total = duration.inWholeSeconds
    val hours = total / 3_600
    val minutes = (total % 3_600) / 60
    val seconds = total % 60
    return buildString {
        append(hours.toString().padStart(2, '0'))
        append(minutes.toString().padStart(2, '0'))
        append(seconds.toString().padStart(2, '0'))
    }.trimStart('0')
}
