package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.timer.TimerDurationEntry
import de.jeanlucmakiola.clockula.domain.timer.TimerInput
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.AdaptiveFab
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIcon
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSurface
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTabScaffold
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.common.MiuixHorizontalInset
import de.jeanlucmakiola.clockula.ui.common.UndoChipBand
import de.jeanlucmakiola.clockula.ui.shell.LocalLivePillInset
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.components.SnackChipHeight
import de.jeanlucmakiola.floret.components.SnackChipMargin
import de.jeanlucmakiola.floret.identity.animateItemMotion
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * The Timers tab: several timers at once, each with its own controls, and a
 * FAB that opens the full-screen setup page ([TimerSetupScreen]) to start a
 * new one.
 *
 * On an **empty** list the FAB is noise — there is nothing to add a timer
 * *to* yet — so the tab hosts the same readout/keypad/Start the full screen
 * does, inline, in place of a "tap + to start" card: the keypad *is* the
 * empty state, the same call D23 originally made, carried over to the
 * redesigned input. With "Set timers with: Text fields" (#31) the FAB opens
 * the fields in a dialog instead, and an empty tab is the Alarms tab's card.
 */
@Composable
fun TimersScreen(
    onEditTimer: (Long) -> Unit,
    onAddTimer: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TimersViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pillInset = LocalLivePillInset.current
    val addTimer = stringResource(R.string.timers_set_title)
    val pendingUndo by viewModel.pendingUndo.collectAsStateWithLifecycle()
    val undoMessage = stringResource(
        if (pendingUndo?.stopped == true) R.string.timer_stopped else R.string.timer_deleted,
    )

    val loaded = state as? TimersUiState.Loaded
    val rows = loaded?.rows
    // With text fields (#31) the FAB opens them and the empty tab is a card;
    // with the keypad an empty tab *is* the keypad, so there is no FAB.
    val fields = loaded?.input == TimerInput.FIELDS
    val hasFab = rows != null && (rows.isNotEmpty() || fields)
    var typingNew by rememberSaveable { mutableStateOf(false) }
    // Deleting the last timer leaves the keypad on screen, and the Undo chip
    // would sit on its bottom row: the keypad, which shrinks to fit, gives up
    // the chip's band while an Undo is on offer.
    val undoBand by animateDpAsState(
        targetValue = if (!hasFab && pendingUndo != null) SnackChipHeight + SnackChipMargin else 0.dp,
        label = "undo-band",
    )

    Box(modifier = modifier.fillMaxSize()) {
        AdaptiveTabScaffold(
            title = stringResource(R.string.tab_timers),
            scrollable = false,
            floatingActionButton = {
                // Only over a list: on an empty tab the keypad is already on
                // screen, and a FAB that opens what is in front of you is noise.
                if (hasFab) {
                    AdaptiveFab(
                        onClick = { if (fields) typingNew = true else onAddTimer() },
                        // The pill is bottom-centre and the FAB bottom-end, so on a
                        // narrow phone they would otherwise overlap (M5 D6).
                        modifier = Modifier.padding(bottom = pillInset),
                    ) {
                        AdaptiveIcon(AppIcons.add(), contentDescription = addTimer)
                    }
                }
            },
        ) { topInset ->
            if (rows != null && rows.isEmpty() && fields) {
                TimersEmptyState(modifier = Modifier.padding(top = topInset + TimersDefaults.ListBottomPadding))
            } else if (rows != null && rows.isEmpty()) {
                // Outside the list, not an item of it: a lazy item has unbounded
                // height, and the keypad needs the real height to fit itself into.
                InlineTimerSetup(
                    onStartNew = viewModel::onStartNew,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topInset, bottom = pillInset + undoBand),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    // Disconnected cards, exactly as the Alarms tab's own list is: each
                    // timer is its own object, not a row of a table.
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(
                        top = topInset + TimersDefaults.ListBottomPadding,
                        bottom = TimersDefaults.ListBottomPadding + TimersDefaults.FabBand + pillInset,
                    ),
                ) {
                    items(rows.orEmpty(), key = { row -> row.id }) { row ->
                        TimerRow(
                            row = row,
                            onOpen = { onEditTimer(row.id) },
                            onStart = { viewModel.onStart(row.id) },
                            onPause = { viewModel.onPause(row.id) },
                            onReset = { viewModel.onStop(row.id) },
                            onAddMinute = { viewModel.onAddMinute(row.id) },
                            onSubtractMinute = { viewModel.onSubtractMinute(row.id) },
                            // No confirmation: the chip's Undo puts the timer back,
                            // still counting (D2's delete still routes through the
                            // engine, so a ringing timer is stopped cleanly rather than
                            // deleted into a stuck ring).
                            onDelete = { viewModel.onDelete(row.id) },
                            // A timer that finishes stays where it is (D22); the motion
                            // is for a row arriving or leaving.
                            modifier = animateItemMotion(),
                        )
                    }
                }
            }
        }
        if (typingNew) {
            TimerDurationDialog(
                title = addTimer,
                confirmLabel = stringResource(R.string.timer_start),
                input = TimerInput.FIELDS,
                onConfirm = {
                    typingNew = false
                    viewModel.onStartNew(it)
                },
                onDismiss = { typingNew = false },
            )
        }
        // Beside the FAB over a list, measured from the same insets the scaffold
        // gives it; above the pill either way.
        UndoChipBand(
            pending = pendingUndo,
            message = undoMessage,
            onUndo = viewModel::onUndoDelete,
            onExpired = viewModel::onUndoExpired,
            isStale = viewModel::isUndoStale,
            onShown = viewModel::onUndoShown,
            endClearance = if (hasFab) TimersDefaults.FabBand else 0.dp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom))
                .padding(bottom = pillInset),
        )
    }
}

/**
 * The empty state: the same readout, keypad and Start [TimerSetupScreen]
 * uses, stacked inline rather than anchored to the thumb zone of a dedicated
 * screen — there is no screen's worth of empty space above it to leave for
 * reach, just the top of a list. The keypad still shrinks to fit the tab
 * ([TimerInputPanel]).
 */
@Composable
private fun InlineTimerSetup(onStartNew: (kotlin.time.Duration) -> Unit, modifier: Modifier = Modifier) {
    // Saveable, not remembered: the typed digits survive rotation *and*
    // process death (D23).
    var digits by rememberSaveable { mutableStateOf("") }
    val entry = TimerDurationEntry(digits)

    TimerInputPanel(
        entry = entry,
        onEntryChange = { digits = it.digits },
        onStart = {
            onStartNew(entry.duration)
            digits = ""
        },
        keypadInThumbZone = false,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 16.dp),
    )
}

/** The empty tab when timers are set with text fields: the Alarms tab's card. */
@Composable
private fun TimersEmptyState(modifier: Modifier = Modifier) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val inset = if (isMiuix) MiuixHorizontalInset else GroupedListInset
    AdaptiveSurface(
        position = Position.Alone,
        modifier = modifier.padding(horizontal = inset),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AdaptiveText(
                text = stringResource(R.string.timers_empty),
                style = if (isMiuix) MiuixTheme.textStyles.headline1 else MaterialTheme.typography.bodyLarge,
                color = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface,
            )
            AdaptiveText(
                text = stringResource(R.string.timers_empty_hint),
                style = if (isMiuix) MiuixTheme.textStyles.body2 else MaterialTheme.typography.bodyMedium,
                color = if (isMiuix) {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}
