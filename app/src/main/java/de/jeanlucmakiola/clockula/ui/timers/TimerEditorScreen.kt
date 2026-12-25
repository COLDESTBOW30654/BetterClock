package de.jeanlucmakiola.clockula.ui.timers

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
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
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.ActionShapes
import de.jeanlucmakiola.clockula.ui.common.AdaptiveDialog
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIcon
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIconButton
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSubScaffold
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSurface
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextButton
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextField
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.common.MiuixHorizontalInset
import de.jeanlucmakiola.clockula.ui.common.RingtonePickerScreen
import de.jeanlucmakiola.clockula.ui.shell.LocalLivePillInset
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.miuixDisplayReadoutStyle
import de.jeanlucmakiola.floret.components.ActionButton
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.InlineTextField
import de.jeanlucmakiola.floret.components.Position
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun TimerEditorScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TimerEditorViewModel = hiltViewModel(),
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker by viewModel.ringtonePicker.collectAsStateWithLifecycle()
    val previewPlaying by viewModel.previewPlaying.collectAsStateWithLifecycle()
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }

    val pickDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> viewModel.onDocumentPicked(uri?.toString()) }

    LaunchedEffect(state) {
        if (state is TimerEditorUiState.Gone) onBack()
    }

    AdaptiveSubScaffold(
        title = stringResource(R.string.timer_editor_title),
        onBack = onBack,
        modifier = modifier,
        predictiveBack = true,
        actions = {
            if (state is TimerEditorUiState.Editing) {
                if (isMiuix) {
                    AdaptiveIconButton(
                        onClick = { confirmingDelete = true },
                        modifier = Modifier.padding(end = 12.dp),
                    ) {
                        AdaptiveIcon(
                            AppIcons.delete(),
                            contentDescription = stringResource(R.string.timer_editor_delete),
                            tint = MiuixTheme.colorScheme.onBackground,
                        )
                    }
                } else {
                    ActionButton(
                        icon = AppIcons.delete(),
                        contentDescription = stringResource(R.string.timer_editor_delete),
                        onClick = { confirmingDelete = true },
                        shape = ActionShapes.Delete,
                    )
                }
            }
        },
    ) {
        val editing = state as? TimerEditorUiState.Editing ?: return@AdaptiveSubScaffold
        TimerEditorContent(editing = editing, viewModel = viewModel)
    }

    if (confirmingDelete && state is TimerEditorUiState.Editing) {
        AdaptiveDialog(
            show = true,
            title = stringResource(R.string.timer_editor_delete),
            summary = stringResource(R.string.timer_editor_delete_confirm),
            onDismissRequest = { confirmingDelete = false },
            confirmButton = {
                AdaptiveTextButton(
                    text = stringResource(R.string.action_delete),
                    primary = true,
                    onClick = {
                        confirmingDelete = false
                        viewModel.onDelete()
                    },
                )
            },
            dismissButton = {
                AdaptiveTextButton(
                    text = stringResource(R.string.action_cancel),
                    onClick = { confirmingDelete = false },
                )
            },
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
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    var editingLength by rememberSaveable { mutableStateOf(false) }

    LengthCard(
        editing = editing,
        position = Position.Top,
        onClick = { if (editing.canEditDuration) editingLength = true },
    )
    if (isMiuix) {
        Spacer(Modifier.height(12.dp))
        Box(modifier = Modifier.padding(horizontal = MiuixHorizontalInset)) {
            AdaptiveTextField(
                value = editing.label,
                onValueChange = viewModel::onLabelTyped,
                label = stringResource(R.string.timer_editor_label),
            )
        }
        Spacer(Modifier.height(12.dp))
        AdaptiveGroupCard {
            SoundRow(editing = editing, onClick = viewModel::onOpenRingtonePicker, position = Position.Alone)
        }
    } else {
        AdaptiveSurface(
            position = Position.Middle,
            modifier = Modifier.padding(horizontal = GroupedListInset),
        ) {
            InlineTextField(
                value = editing.label,
                onValueChange = viewModel::onLabelTyped,
                placeholder = stringResource(R.string.timer_editor_label),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }
        SoundRow(editing = editing, onClick = viewModel::onOpenRingtonePicker, position = Position.Bottom)
    }

    Spacer(Modifier.height(LocalLivePillInset.current))

    if (editingLength) {
        TimerDurationDialog(
            title = stringResource(R.string.timer_editor_duration),
            onConfirm = {
                viewModel.onDurationCommitted(it)
                editingLength = false
            },
            onDismiss = { editingLength = false },
        )
    }
}

@Composable
private fun LengthCard(
    editing: TimerEditorUiState.Editing,
    onClick: () -> Unit,
    position: Position,
    modifier: Modifier = Modifier,
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    AdaptiveSurface(
        position = position,
        modifier = modifier.padding(horizontal = if (isMiuix) MiuixHorizontalInset else GroupedListInset),
        insideMargin = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        onClick = onClick,
    ) {
        Column(modifier = if (isMiuix) Modifier else Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
            AdaptiveText(
                text = ClockFormat.countdown(editing.duration),
                style = if (isMiuix) miuixDisplayReadoutStyle() else MaterialTheme.typography.displayMedium,
                fontWeight = if (isMiuix) FontWeight.Light else FontWeight.Bold,
                color = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface,
            )
            if (!editing.canEditDuration) {
                AdaptiveText(
                    text = stringResource(R.string.timer_editor_duration_locked),
                    style = if (isMiuix) MiuixTheme.textStyles.body2 else MaterialTheme.typography.bodyMedium,
                    color = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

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
    AdaptiveRow(
        title = stringResource(R.string.timer_editor_sound),
        summary = summary.joinToString("\n"),
        position = position,
        showArrow = true,
        onClick = onClick,
    )
}
