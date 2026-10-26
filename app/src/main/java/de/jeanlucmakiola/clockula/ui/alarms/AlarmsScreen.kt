package de.jeanlucmakiola.clockula.ui.alarms

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.ui.common.UndoChipBand
import de.jeanlucmakiola.clockula.ui.common.rememberAlarmTimeFormatter
import de.jeanlucmakiola.clockula.ui.ring.AlarmRingActivity
import de.jeanlucmakiola.clockula.ui.shell.LocalLivePillInset
import de.jeanlucmakiola.clockula.ui.shell.ShellOverflowMenu
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedSurface
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.identity.animateItemMotion
import kotlinx.coroutines.flow.collectLatest

/**
 * The Alarms tab: a live list of alarms, each saying when it will ring, and a
 * FAB that creates one and opens its editor.
 *
 * A `LazyColumn` inside `CollapsingScaffold(scrollable = false)`: an alarm list
 * is short in practice but unbounded in principle, and the lazy list gets the
 * top bar's collapse for free through the shared nested-scroll connection
 * (M5 D4).
 */
@Composable
fun AlarmsScreen(
    onEditAlarm: (Long) -> Unit,
    onCreateAlarm: (Long) -> Unit,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
    dismissCandidates: LongArray = LongArray(0),
    onDismissCandidatesConsumed: () -> Unit = {},
    viewModel: AlarmsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val rows = (state as? AlarmsUiState.Loaded)?.rows
    val context = LocalContext.current
    val pillInset = LocalLivePillInset.current
    val addAlarm = stringResource(R.string.alarms_add)
    val pendingUndo by viewModel.pendingUndo.collectAsStateWithLifecycle()
    val formatTime = rememberAlarmTimeFormatter()
    val undoMessage = pendingUndo?.let { stringResource(R.string.alarm_deleted, formatTime(it.alarm.time)) }

    LaunchedEffect(viewModel) {
        // The FAB creates the alarm and the editor edits a persisted row, so
        // the id to navigate to arrives from the ViewModel (M5 D2, D22).
        viewModel.openEditor.collectLatest(onCreateAlarm)
    }

    Box(modifier = modifier.fillMaxSize()) {
        CollapsingScaffold(
            title = stringResource(R.string.tab_alarms),
            scrollable = false,
            actions = {
                ShellOverflowMenu(onOpenSettings = onOpenSettings)
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = viewModel::onAddAlarm,
                    // The pill is bottom-centre and the FAB bottom-end, so on a
                    // narrow phone they would otherwise overlap (M5 D6).
                    modifier = Modifier.padding(bottom = pillInset),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = addAlarm)
                }
            },
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(
                    top = AlarmsDefaults.ListBottomPadding,
                    bottom = AlarmsDefaults.ListBottomPadding + AlarmsDefaults.FabBand + pillInset,
                ),
            ) {
                if (rows != null && rows.isEmpty()) {
                    item { AlarmsEmptyState() }
                }
                items(rows.orEmpty(), key = { row -> row.id }) { row ->
                    AlarmRow(
                        row = row,
                        // A ringing alarm's row leads back to its ring screen, the
                        // way out if its notification was swiped away.
                        onClick = {
                            if (row.ringing) {
                                context.startActivity(
                                    Intent(context, AlarmRingActivity::class.java)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            } else {
                                onEditAlarm(row.id)
                            }
                        },
                        onToggle = { enabled -> viewModel.onToggleEnabled(row.id, enabled) },
                        onDismissComing = {
                            row.dismissibleFireAt?.let { viewModel.onDismissComing(row.id, it) }
                        },
                        // No confirmation: the chip's Undo is the safety net.
                        onDelete = { viewModel.onDelete(row.id) },
                        // An alarm whose time changed slides to its new place
                        // instead of teleporting.
                        modifier = animateItemMotion(),
                    )
                }
            }
        }
        // Beside the FAB, not stacked above it as a snackbar would be: the band is
        // the FAB's own, measured from the same insets the scaffold gives it.
        val chipBand = Modifier
            .align(Alignment.BottomStart)
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom))
            .padding(bottom = pillInset)
        // One chip at a time in the band: an Undo still open has it, and an
        // "Alarm in …" waits for it, kept until a screen has shown it.
        if (pendingUndo == null) {
            AlarmSetChipBand(
                notice = viewModel.alarmSetNotice,
                onShown = viewModel::onAlarmSetNoticeShown,
                endClearance = AlarmsDefaults.FabBand,
                modifier = chipBand,
            )
        }
        // The deletion lives in a singleton, not here: one made in the editor
        // arrives after the editor has gone.
        UndoChipBand(
            pending = pendingUndo,
            message = undoMessage.orEmpty(),
            onUndo = viewModel::onUndoDelete,
            onExpired = viewModel::onUndoExpired,
            isStale = viewModel::isUndoStale,
            onShown = viewModel::onUndoShown,
            endClearance = AlarmsDefaults.FabBand,
            modifier = chipBand,
        )
    }

    // "Which alarm should I dismiss?" — asked only when a search named more
    // than one, and answered out of the rows already on screen (M9 D13).
    if (dismissCandidates.isNotEmpty() && rows != null) {
        val chosen = DismissChooser.rowsFor(rows, dismissCandidates.toList())
        if (chosen.isEmpty()) {
            // Every candidate has since gone: there is nothing to ask about.
            LaunchedEffect(dismissCandidates) { onDismissCandidatesConsumed() }
        } else {
            DismissAlarmDialog(
                rows = chosen,
                onDismissAlarm = { alarmId ->
                    viewModel.onDismissUpcoming(alarmId)
                    onDismissCandidatesConsumed()
                },
                onCancel = onDismissCandidatesConsumed,
            )
        }
    }
}

/** A real empty state, not a flash: the list has loaded and there is nothing in it. */
@Composable
private fun AlarmsEmptyState(modifier: Modifier = Modifier) {
    GroupedSurface(
        position = Position.Alone,
        modifier = modifier.padding(horizontal = GroupedListInset),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.alarms_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.alarms_empty_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
