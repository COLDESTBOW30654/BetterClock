package de.jeanlucmakiola.clockula.ui.worldclock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.worldclock.WorldClocks
import de.jeanlucmakiola.clockula.ui.common.ActionShapes
import de.jeanlucmakiola.clockula.ui.common.rememberLocalTimeFormatter
import de.jeanlucmakiola.clockula.ui.shell.LocalLivePillInset
import de.jeanlucmakiola.clockula.ui.shell.ShellOverflowMenu
import de.jeanlucmakiola.floret.components.ActionButton
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedSurface
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.components.ReorderableColumn
import de.jeanlucmakiola.floret.identity.byDensity
import java.time.LocalTime

/**
 * The World clock tab: a hero analog face for **home**, then the cities, each
 * with its offset and day relative to home.
 *
 * Under the face, the home time is repeated as a digital readout in the app's
 * 12/24-hour format. This reverses D11, which left it out because an analog
 * face that also prints its own time is a face nobody looks at: reading the
 * exact minute off a dial is slower than reading it off digits, and that
 * minute is what most visits to the tab are for. The face still carries what
 * digits cannot: day or night at home, at a glance. The caption is where the
 * ICU long zone name is shown, which is the one place it earns its length.
 *
 * The compact home clock (#29) trades the face for a row like the cities',
 * for whoever wants the tab dense and digital throughout. The automatic local
 * clock then sits under that row exactly as it sits under the face.
 *
 * `scrollable` stays true: `ReorderableColumn` is not lazy and cannot live
 * inside a `LazyColumn`, and a list capped at twenty-four rows is exactly the
 * shape it was written for (D12).
 */
@Composable
fun WorldClockScreen(
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: WorldClockViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // A language change recreates the activity and nothing else tells the
    // tab: without this, city names would wait for the next minute's tick.
    LifecycleResumeEffect(viewModel) {
        viewModel.onResumed()
        onPauseOrDispose {}
    }
    val picker by viewModel.picker.collectAsStateWithLifecycle()
    val pillInset = LocalLivePillInset.current
    val loaded = state as? WorldClockUiState.Loaded
    val formatTime = rememberLocalTimeFormatter(withSeconds = loaded?.showSeconds == true)
    // What TalkBack is given, always to the minute: see WorldClockRow.
    val formatSpokenTime = rememberLocalTimeFormatter()
    val rowTimeStyle = rememberRowTimeStyle(showSeconds = loaded?.showSeconds == true, formatTime = formatTime)

    // Saveable, not remembered: a rotation mid-confirmation must not lose the
    // question it was asking (D13).
    var pendingRemoval by rememberSaveable { mutableStateOf<Long?>(null) }

    val addLabel = stringResource(R.string.world_clock_add)
    val limitLabel = stringResource(R.string.world_clock_limit, WorldClocks.MAX)

    CollapsingScaffold(
        title = stringResource(R.string.tab_world_clock),
        modifier = modifier,
        actions = {
            ActionButton(
                icon = Icons.Rounded.Home,
                contentDescription = stringResource(R.string.world_clock_home_action),
                onClick = viewModel::onOpenHomePicker,
                shape = ActionShapes.Home,
            )
            ShellOverflowMenu(onOpenSettings = onOpenSettings)
        },
        floatingActionButton = {
            val canAdd = loaded?.canAdd != false
            ExtendedFloatingActionButton(
                onClick = { if (canAdd) viewModel.onOpenAddPicker() },
                // The pill is bottom-centre and the FAB bottom-end, so on a
                // narrow phone they would otherwise overlap (M5 D6).
                modifier = Modifier
                    .padding(bottom = pillInset)
                    // Past the cap the FAB says why rather than going missing:
                    // a control that vanishes is a control nobody can ask about.
                    .semantics { if (!canAdd) contentDescription = limitLabel },
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Text(addLabel, modifier = Modifier.padding(start = 8.dp))
            }
        },
    ) {
        if (loaded != null) {
            if (loaded.compactHome) {
                HomeClockRow(
                    home = loaded.home,
                    formatTime = formatTime,
                    formatSpokenTime = formatSpokenTime,
                    timeStyle = rowTimeStyle,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Spacer(Modifier.height(8.dp))
            } else {
                HomeFace(
                    home = loaded.home,
                    showSeconds = loaded.showSeconds,
                    formatTime = formatTime,
                    formatSpokenTime = formatSpokenTime,
                )
            }

            // Above the saved cities and outside their column: it is not one
            // of them, and a drag must not be able to land between the two.
            loaded.local?.let { local ->
                LocalClockRow(
                    row = local,
                    formatTime = formatTime,
                    formatSpokenTime = formatSpokenTime,
                    timeStyle = rowTimeStyle,
                )
                Spacer(Modifier.height(8.dp))
            }

            if (loaded.rows.isEmpty()) {
                EmptyWorldClocks()
            } else {
                // The column is handed ids, not rows: it re-seeds its working
                // order whenever its items change, and rows that tick (every
                // second with seconds on) would snap a drag back mid-gesture.
                val rowsById = loaded.rows.associateBy { it.id }
                ReorderableColumn(
                    items = loaded.rows.map { it.id },
                    keyOf = { it },
                    onReorder = viewModel::onReorder,
                    modifier = Modifier.fillMaxWidth(),
                    // Shorter in the compact density, as floret's own card rows are.
                    rowHeight = byDensity(80.dp, 64.dp),
                ) { id, position, dragHandle, isDragging ->
                    // Always present while the column re-seeds in composition;
                    // drawn as nothing rather than crashing if that ever lags.
                    val row = rowsById[id] ?: return@ReorderableColumn
                    WorldClockRow(
                        row = row,
                        position = position,
                        formatTime = formatTime,
                        formatSpokenTime = formatSpokenTime,
                        timeStyle = rowTimeStyle,
                        dragHandle = dragHandle,
                        isDragging = isDragging,
                        // Remembered per id: a row that ticks every second must
                        // not hand TalkBack new custom actions every second.
                        onMoveUp = remember(id) { { viewModel.onMoveUp(id) } },
                        onMoveDown = remember(id) { { viewModel.onMoveDown(id) } },
                        onRemove = remember(id) { { pendingRemoval = id } },
                    )
                }
            }

            // Past the cap the FAB refuses, and a refusal only a screen reader
            // can hear is a dead button to everybody else.
            if (!loaded.canAdd) {
                LimitNote(label = limitLabel)
            }
        }
        Spacer(Modifier.height(WorldClockDefaults.ListBottomPadding + FabBand + pillInset))
    }

    picker?.let { open ->
        ZonePickerScreen(
            state = open,
            onQueryChange = viewModel::onQueryChange,
            onPickZone = viewModel::onPickZone,
            onPickDeviceZone = viewModel::onPickDeviceZone,
            onDismiss = viewModel::onDismissPicker,
        )
    }

    // The cheap moment to ask is before, so there is no undo chip — the same
    // trade M5 and M6 made for alarms and timers (D13).
    val removing = pendingRemoval?.let { id -> loaded?.rows?.firstOrNull { it.id == id } }
    if (removing != null) {
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { Text(stringResource(R.string.world_clock_remove_title, removing.name)) },
            text = { Text(stringResource(R.string.world_clock_remove_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.onRemove(removing.id)
                        pendingRemoval = null
                    },
                ) {
                    Text(stringResource(R.string.action_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoval = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun HomeFace(
    home: HomeFaceState,
    showSeconds: Boolean,
    formatTime: (LocalTime) -> String,
    formatSpokenTime: (LocalTime) -> String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GroupedListInset, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Hidden from TalkBack: the readout below says the same time.
        WorldClockFace(
            time = home.time,
            dayFraction = home.dayFraction,
            showSecondHand = showSeconds,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        // One TalkBack stop for the time and whose time it is ("14:05, Home,
        // Berlin, Central European Standard Time") rather than four. Not a
        // live region: it would recite the clock every minute for as long as
        // the tab was open, the mistake M4 already refused for the live pill.
        Column(
            modifier = Modifier.semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Spoken to the minute: with seconds on, a merged node whose text
            // changed every second would be re-announced every second. Set as
            // the text, not a description, so the merge still reads "Home",
            // the city and the zone name after it.
            val spokenTime = formatSpokenTime(home.time)
            Text(
                text = formatTime(home.time),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                // With seconds, one line that shrinks to fit rather than a
                // readout that wraps, and moves the list, as the hour widens.
                maxLines = if (showSeconds) 1 else Int.MAX_VALUE,
                autoSize = if (showSeconds) {
                    TextAutoSize.StepBased(maxFontSize = MaterialTheme.typography.displaySmall.fontSize)
                } else {
                    null
                },
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .clearAndSetSemantics { text = AnnotatedString(spokenTime) },
            )
            // The face has no other label saying whose time it is, and a city
            // here is otherwise indistinguishable from a city in the list below.
            Text(
                text = stringResource(R.string.world_clock_home),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Text(
                text = home.city,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            // The one place the ICU long zone name earns its length.
            home.zoneName?.let { name ->
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** A real empty state: nothing is seeded, so a fresh install really has no rows. */
@Composable
private fun EmptyWorldClocks() {
    GroupedSurface(
        position = Position.Alone,
        modifier = Modifier.padding(horizontal = GroupedListInset),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.world_clocks_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.world_clock_empty_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The cap, in words a sighted user can read. M3's `ExtendedFloatingActionButton`
 * has no `enabled` parameter to dim the FAB with, so the reason the Add button
 * does nothing is said on the screen as well as in its content description
 * (D12).
 */
@Composable
private fun LimitNote(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GroupedListInset, vertical = 12.dp),
    )
}

/** What the extended FAB keeps clear below the last row. */
private val FabBand = 72.dp
