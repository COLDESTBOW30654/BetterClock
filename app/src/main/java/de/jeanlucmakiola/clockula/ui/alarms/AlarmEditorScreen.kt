package de.jeanlucmakiola.clockula.ui.alarms

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.ui.common.RingtonePickerScreen
import de.jeanlucmakiola.clockula.ui.common.rememberAlarmTimeFormatter
import de.jeanlucmakiola.clockula.ui.shell.LocalLivePillInset
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.GroupedSectionHeader
import de.jeanlucmakiola.floret.components.GroupedSurface
import de.jeanlucmakiola.floret.components.InlineTextField
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.components.positionOf
import java.time.LocalDate

/** Which override picker is open. Null is "none"; the ringtone picker is the ViewModel's. */
private enum class OpenPicker { SCHEDULE_DATE, PAUSE, VIBRATE, VOLUME_RAMP, SNOOZE_LENGTH, SNOOZE_LIMIT, CHALLENGE }

/**
 * The alarm editor: every control writes at once, so there is no Save button,
 * no dirty state and no discard dialog — back is just back (M5 D22).
 */
@Composable
fun AlarmEditorScreen(
    onBack: () -> Unit,
    openTimePicker: Boolean = false,
    modifier: Modifier = Modifier,
    viewModel: AlarmEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker by viewModel.ringtonePicker.collectAsStateWithLifecycle()
    val previewPlaying by viewModel.previewPlaying.collectAsStateWithLifecycle()
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    val formatTime = rememberAlarmTimeFormatter()

    // Registered unconditionally, and deliberately **not** inside the
    // `picker?.let` below: the picker's open flag is ViewModel state that does
    // not survive process death, so a launcher registered only while the picker
    // is on screen would not be there to take a result restored into a fresh
    // process — and the file the user picked would be discarded in silence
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
        if (state is AlarmEditorUiState.Gone) onBack()
    }

    CollapsingScaffold(
        title = stringResource(R.string.editor_title),
        onBack = onBack,
        modifier = modifier,
        predictiveBack = true,
        // In the snackbar slot, so it follows the predictive-back preview, and
        // lifted over the live pill, which floats above every screen.
        snackbarHost = {
            AlarmSetChipBand(
                notice = viewModel.alarmSetNotice,
                onShown = viewModel::onAlarmSetNoticeShown,
                modifier = Modifier.padding(bottom = LocalLivePillInset.current),
            )
        },
        actions = {
            if (state is AlarmEditorUiState.Editing) {
                IconButton(onClick = { confirmingDelete = true }) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.editor_delete),
                    )
                }
            }
        },
    ) {
        val editing = state as? AlarmEditorUiState.Editing ?: return@CollapsingScaffold
        AlarmEditorContent(
            editing = editing,
            viewModel = viewModel,
            openTimePicker = openTimePicker,
        )
    }

    val editing = state as? AlarmEditorUiState.Editing
    if (confirmingDelete && editing != null) {
        DeleteConfirmation(
            time = formatTime(editing.time),
            onConfirm = {
                confirmingDelete = false
                viewModel.onDelete()
            },
            onDismiss = { confirmingDelete = false },
        )
    }

    picker?.let { pickerState ->
        val editing = state as? AlarmEditorUiState.Editing
        RingtonePickerScreen(
            state = pickerState,
            defaultUri = editing?.defaults?.alarmRingtoneUri,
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
private fun AlarmEditorContent(
    editing: AlarmEditorUiState.Editing,
    viewModel: AlarmEditorViewModel,
    openTimePicker: Boolean,
) {
    // Saveable, not remembered: a dialog open across a rotation must still be
    // open afterwards — `AlarmTimePickerDialog` already saves its own display
    // mode, so remembering the flag that hosts it would throw the dialog away
    // and keep the mode (M5 D22's "back is just back" is about writes, not
    // about losing a half-entered time).
    var openPicker by rememberSaveable { mutableStateOf<OpenPicker?>(null) }
    var pickingTime by rememberSaveable { mutableStateOf(openTimePicker) }
    // True until the picker a new alarm opens on is first closed: cancelling
    // that one still leaves a freshly set alarm to announce (#19).
    var pickingNewAlarm by rememberSaveable { mutableStateOf(openTimePicker) }
    // Epoch days, so they survive a rotation; read from the clock when a date
    // picker opens, never from a render that may be minutes old.
    var earliestDay by rememberSaveable { mutableStateOf(editing.earliestScheduleDate.toEpochDay()) }
    var todayDay by rememberSaveable { mutableStateOf(editing.today.toEpochDay()) }
    val openDatePicker = { picker: OpenPicker ->
        val bounds = viewModel.datePickerBounds()
        earliestDay = bounds.earliestScheduleDate.toEpochDay()
        todayDay = bounds.today.toEpochDay()
        viewModel.onOpenDatePicker()
        openPicker = picker
    }

    TimeCard(time = editing.time, onClick = { pickingTime = true })
    Spacer(Modifier.height(16.dp))
    LabelField(label = editing.label, onLabelTyped = viewModel::onLabelTyped)

    GroupedSectionHeader(stringResource(R.string.editor_repeat))
    // The days, then the date a one-shot rings on — or, for a repeating
    // alarm, its pause and the skip: one group, so the three ways of saying
    // "not that day" sit together.
    val repeatRows = if (editing.canSkipNext) 3 else 2
    RepeatDaySelector(
        repeatDays = editing.repeatDays,
        onDayToggled = viewModel::onDayToggled,
        position = positionOf(0, repeatRows),
    )
    if (editing.canSkipNext) {
        GroupedRow(
            title = stringResource(R.string.editor_pause),
            summary = editing.pause?.let { pauseRangeText(it) }
                ?: stringResource(R.string.editor_pause_none),
            position = positionOf(1, repeatRows),
            onClick = { openDatePicker(OpenPicker.PAUSE) },
        )
        GroupedRow(
            title = stringResource(R.string.editor_skip_next),
            summary = stringResource(R.string.editor_skip_next_summary),
            position = positionOf(2, repeatRows),
            trailing = {
                Switch(
                    checked = editing.skipNextOccurrence,
                    onCheckedChange = viewModel::onSkipNextChanged,
                )
            },
            onClick = { viewModel.onSkipNextChanged(!editing.skipNextOccurrence) },
        )
    } else {
        GroupedRow(
            title = stringResource(R.string.editor_schedule),
            summary = editing.scheduledDate?.let { scheduledDateText(it) }
                ?: stringResource(R.string.editor_schedule_none),
            position = positionOf(1, repeatRows),
            onClick = { openDatePicker(OpenPicker.SCHEDULE_DATE) },
        )
    }

    GroupedSectionHeader(stringResource(R.string.editor_section_sound))
    SoundRow(editing = editing, position = positionOf(0, 3), onClick = viewModel::onOpenRingtonePicker)
    GroupedRow(
        title = stringResource(R.string.editor_vibrate),
        summary = overrideSummary(editing.vibrate.inherited, vibrateText(editing.vibrate.value)),
        position = positionOf(1, 3),
        onClick = { openPicker = OpenPicker.VIBRATE },
    )
    GroupedRow(
        title = stringResource(R.string.editor_volume_ramp),
        summary = overrideSummary(
            editing.volumeRampSeconds.inherited,
            volumeRampText(editing.volumeRampSeconds.value),
        ),
        position = positionOf(2, 3),
        onClick = { openPicker = OpenPicker.VOLUME_RAMP },
    )

    GroupedSectionHeader(stringResource(R.string.editor_section_snooze))
    GroupedRow(
        title = stringResource(R.string.editor_snooze_length),
        summary = overrideSummary(
            editing.snoozeMinutes.inherited,
            snoozeMinutesText(editing.snoozeMinutes.value),
        ),
        position = positionOf(0, 3),
        onClick = { openPicker = OpenPicker.SNOOZE_LENGTH },
    )
    GroupedRow(
        title = stringResource(R.string.editor_snooze_limit),
        summary = overrideSummary(
            editing.snoozeLimit.inherited,
            snoozeLimitText(editing.snoozeLimit.value),
        ),
        position = positionOf(1, 3),
        onClick = { openPicker = OpenPicker.SNOOZE_LIMIT },
    )
    GroupedRow(
        title = stringResource(R.string.editor_dismiss_challenge),
        summary = overrideSummary(
            editing.dismissChallenge.inherited,
            challengeText(editing.dismissChallenge.value),
        ),
        position = positionOf(2, 3),
        onClick = { openPicker = OpenPicker.CHALLENGE },
    )

    Spacer(Modifier.height(LocalLivePillInset.current))

    if (pickingTime) {
        AlarmTimePickerDialog(
            initial = editing.time,
            onConfirm = { hour, minute ->
                viewModel.onTimePicked(hour, minute)
                pickingTime = false
                pickingNewAlarm = false
            },
            onDismiss = {
                if (pickingNewAlarm) viewModel.onNewAlarmTimeKept()
                pickingTime = false
                pickingNewAlarm = false
            },
        )
    }
    when (openPicker) {
        null -> Unit
        OpenPicker.SCHEDULE_DATE -> ScheduleDatePickerDialog(
            initial = editing.scheduledDate,
            earliest = LocalDate.ofEpochDay(earliestDay),
            onConfirm = {
                viewModel.onScheduledDateChosen(it)
                openPicker = null
            },
            onRemove = editing.scheduledDate?.let {
                {
                    viewModel.onScheduledDateChosen(null)
                    openPicker = null
                }
            },
            onDismiss = { openPicker = null },
        )
        OpenPicker.PAUSE -> PauseRangePickerDialog(
            initial = editing.pause,
            today = LocalDate.ofEpochDay(todayDay),
            onConfirm = {
                viewModel.onPauseChosen(it)
                openPicker = null
            },
            onRemove = editing.pause?.let {
                {
                    viewModel.onPauseChosen(null)
                    openPicker = null
                }
            },
            onDismiss = { openPicker = null },
        )
        OpenPicker.VIBRATE -> VibratePicker(
            stored = editing.vibrate.value.takeUnless { editing.vibrate.inherited },
            default = editing.defaults.vibrate,
            onSelect = viewModel::onVibrateChanged,
            onDismiss = { openPicker = null },
        )
        OpenPicker.VOLUME_RAMP -> VolumeRampPicker(
            stored = editing.volumeRampSeconds.value.takeUnless { editing.volumeRampSeconds.inherited },
            default = editing.defaults.volumeRampSeconds,
            onSelect = viewModel::onVolumeRampChanged,
            onDismiss = { openPicker = null },
        )
        OpenPicker.SNOOZE_LENGTH -> SnoozeLengthPicker(
            stored = editing.snoozeMinutes.value.takeUnless { editing.snoozeMinutes.inherited },
            default = editing.defaults.snoozeMinutes,
            onSelect = viewModel::onSnoozeMinutesChanged,
            onDismiss = { openPicker = null },
        )
        OpenPicker.SNOOZE_LIMIT -> SnoozeLimitPicker(
            stored = editing.snoozeLimit.value.takeUnless { editing.snoozeLimit.inherited },
            default = editing.defaults.snoozeLimit,
            onSelect = viewModel::onSnoozeLimitChanged,
            onDismiss = { openPicker = null },
        )
        OpenPicker.CHALLENGE -> DismissChallengePicker(
            stored = editing.dismissChallenge.value.takeUnless { editing.dismissChallenge.inherited },
            default = editing.defaults.dismissChallenge,
            onSelect = viewModel::onDismissChallengeChanged,
            onDismiss = { openPicker = null },
        )
    }
}

/** The time itself, at display size — the one place in the app where it is the page. */
@Composable
private fun TimeCard(time: TimeOfDay, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val formatTime = rememberAlarmTimeFormatter()
    GroupedSurface(
        position = Position.Alone,
        modifier = modifier.padding(horizontal = GroupedListInset),
        onClick = onClick,
    ) {
        Text(
            text = formatTime(time),
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
        )
    }
}

@Composable
private fun LabelField(label: String, onLabelTyped: (String) -> Unit, modifier: Modifier = Modifier) {
    GroupedSurface(
        position = Position.Alone,
        modifier = modifier.padding(horizontal = GroupedListInset),
    ) {
        InlineTextField(
            value = label,
            onValueChange = onLabelTyped,
            placeholder = stringResource(R.string.editor_label_placeholder),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        )
    }
}

@Composable
private fun SoundRow(
    editing: AlarmEditorUiState.Editing,
    position: Position,
    onClick: () -> Unit,
) {
    val silent = stringResource(R.string.ringtone_silent)
    val unknown = stringResource(R.string.ringtone_unknown)
    val deviceDefault = stringResource(R.string.ringtone_device_default)
    val ringtone = editing.ringtone
    val value = when {
        ringtone.silent -> silent
        ringtone.effectiveUri == null -> deviceDefault
        else -> ringtone.title ?: unknown
    }
    val disclosures = buildList {
        if (ringtone.unavailable) add(stringResource(R.string.ringtone_unavailable))
        if (ringtone.accessMayLapse) add(stringResource(R.string.ringtone_access_may_lapse))
    }
    GroupedRow(
        title = stringResource(R.string.editor_ringtone),
        summary = (listOf(overrideSummary(ringtone.inherited, value)) + disclosures)
            .joinToString("\n"),
        position = position,
        onClick = onClick,
    )
}

/**
 * A confirmation that names the alarm, deliberately instead of an undo chip:
 * an accidentally deleted alarm is discovered at 07:00, not now, so the cheap
 * moment to ask is before (M5 D29).
 */
@Composable
private fun DeleteConfirmation(time: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.editor_delete_title)) },
        text = { Text(stringResource(R.string.editor_delete_message, time)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_delete)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
