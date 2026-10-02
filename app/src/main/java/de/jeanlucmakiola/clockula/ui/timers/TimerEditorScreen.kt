package de.jeanlucmakiola.clockula.ui.timers

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.domain.timer.TimerDurationEntry
import de.jeanlucmakiola.clockula.ui.common.RingtonePickerScreen
import de.jeanlucmakiola.clockula.ui.shell.LocalLivePillInset
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.GroupedSurface
import de.jeanlucmakiola.floret.components.InlineTextField
import de.jeanlucmakiola.floret.components.Position

/**
 * The timer editor: a label, the length — **only while the timer is idle**
 * (D3) — and the one per-timer override a timer has, its ringtone (D27).
 * Every control writes at once, so there is no Save button, no dirty state and
 * no discard dialog: back is just back (M5 D22).
 */
@Composable
fun TimerEditorScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TimerEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker by viewModel.ringtonePicker.collectAsStateWithLifecycle()
    val previewPlaying by viewModel.previewPlaying.collectAsStateWithLifecycle()
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }

    // Registered unconditionally, and deliberately not inside the `picker?.let`
    // below: the picker's open flag is ViewModel state that does not survive
    // process death, so a launcher registered only while the picker is on
    // screen would not be there to take a result restored into a fresh process
    // (M5 D20).
    val pickDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        // The Uri never crosses into the ViewModel, which is what keeps it
        // JVM-testable. A cancelled pick is a null, which changes nothing.
        viewModel.onDocumentPicked(uri?.toString())
    }

    LaunchedEffect(state) {
        // Deleted here, or somewhere else: there is nothing left to edit.
        if (state is TimerEditorUiState.Gone) onBack()
    }

    CollapsingScaffold(
        title = stringResource(R.string.timer_editor_title),
        onBack = onBack,
        modifier = modifier,
        predictiveBack = true,
        actions = {
            if (state is TimerEditorUiState.Editing) {
                IconButton(onClick = { confirmingDelete = true }) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.timer_editor_delete),
                    )
                }
            }
        },
    ) {
        val editing = state as? TimerEditorUiState.Editing ?: return@CollapsingScaffold
        TimerEditorContent(editing = editing, viewModel = viewModel)
    }

    if (confirmingDelete && state is TimerEditorUiState.Editing) {
        DeleteConfirmation(
            onConfirm = {
                confirmingDelete = false
                viewModel.onDelete()
            },
            onDismiss = { confirmingDelete = false },
        )
    }

    picker?.let { pickerState ->
        val editing = state as? TimerEditorUiState.Editing
        RingtonePickerScreen(
            state = pickerState,
            defaultUri = editing?.defaults?.timerRingtoneUri,
            onChoose = viewModel::onRingtoneChosen,
            playingUri = previewPlaying,
            onPreview = viewModel::onPreview,
            onPickFile = { pickDocument.launch(arrayOf(AUDIO_MIME)) },
            onDismiss = viewModel::onCloseRingtonePicker,
        )
    }
}

private const val AUDIO_MIME = "audio/*"

@Composable
private fun TimerEditorContent(
    editing: TimerEditorUiState.Editing,
    viewModel: TimerEditorViewModel,
) {
    // Saveable, not remembered: a dialog open across a rotation must still be
    // open afterwards (M5's lesson).
    var editingLength by rememberSaveable { mutableStateOf(false) }
    var digits by rememberSaveable { mutableStateOf("") }
    val entry = TimerDurationEntry(digits)

    LengthCard(
        editing = editing,
        position = Position.Top,
        onClick = {
            if (editing.canEditDuration) {
                digits = ""
                editingLength = true
            }
        },
    )
    LabelField(label = editing.label, onLabelTyped = viewModel::onLabelTyped, position = Position.Middle)

    SoundRow(editing = editing, onClick = viewModel::onOpenRingtonePicker, position = Position.Bottom)

    Spacer(Modifier.height(LocalLivePillInset.current))

    if (editingLength) {
        // The same keypad the setup panel uses, over the same pure state
        // machine: one answer to "type a duration" in the whole app (D23).
        AlertDialog(
            onDismissRequest = { editingLength = false },
            title = { Text(stringResource(R.string.timer_editor_duration)) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TimerDurationReadout(entry = entry)
                    Spacer(Modifier.height(16.dp))
                    TimerKeypad(
                        onDigit = { digits = entry.plusDigit(it).digits },
                        onDoubleZero = { digits = entry.plusDoubleZero().digits },
                        onBackspace = { digits = entry.backspace().digits },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.onDurationCommitted(entry.duration)
                        editingLength = false
                    },
                    enabled = entry.canStart,
                ) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingLength = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

/** The configured length, at display size — the one thing this page is about. */
@Composable
private fun LengthCard(
    editing: TimerEditorUiState.Editing,
    onClick: () -> Unit,
    position: Position,
    modifier: Modifier = Modifier,
) {
    GroupedSurface(
        position = position,
        modifier = modifier.padding(horizontal = GroupedListInset),
        onClick = onClick,
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
            Text(
                text = ClockFormat.countdown(editing.duration),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!editing.canEditDuration) {
                // Refused rather than silently ignored: changing the length of a
                // countdown already under way is ambiguous, and every answer is
                // a surprise (D3).
                Text(
                    text = stringResource(R.string.timer_editor_duration_locked),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LabelField(
    label: String,
    onLabelTyped: (String) -> Unit,
    position: Position,
    modifier: Modifier = Modifier,
) {
    GroupedSurface(
        position = position,
        modifier = modifier.padding(horizontal = GroupedListInset),
    ) {
        InlineTextField(
            value = label,
            onValueChange = onLabelTyped,
            placeholder = stringResource(R.string.timer_editor_label),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        )
    }
}

/** M5's picker, so every one of its behaviours arrives here for free (D27). */
@Composable
private fun SoundRow(editing: TimerEditorUiState.Editing, onClick: () -> Unit, position: Position) {
    val silent = stringResource(R.string.ringtone_silent)
    val unknown = stringResource(R.string.ringtone_unknown)
    val deviceDefault = stringResource(R.string.ringtone_device_default)
    val appDefault = stringResource(R.string.override_app_default)
    val ringtone = editing.ringtone
    val value = when {
        ringtone.silent -> silent
        ringtone.effectiveUri == null -> deviceDefault
        else -> ringtone.title ?: unknown
    }
    val summary = buildList {
        add(if (ringtone.inherited) "$appDefault ($value)" else value)
        if (ringtone.unavailable) add(stringResource(R.string.ringtone_unavailable))
        if (ringtone.accessMayLapse) add(stringResource(R.string.ringtone_access_may_lapse))
    }
    GroupedRow(
        title = stringResource(R.string.timer_editor_sound),
        summary = summary.joinToString("\n"),
        position = position,
        onClick = onClick,
    )
}

/**
 * A confirmation rather than an undo chip: M5's answer, and the cheap moment
 * to ask is before.
 */
@Composable
private fun DeleteConfirmation(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.timer_editor_delete)) },
        text = { Text(stringResource(R.string.timer_editor_delete_confirm)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_delete)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
