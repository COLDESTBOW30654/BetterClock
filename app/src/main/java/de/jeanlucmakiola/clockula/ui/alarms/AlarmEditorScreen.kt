package de.jeanlucmakiola.clockula.ui.alarms

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.alarm.PreviewOccurrence
import de.jeanlucmakiola.clockula.domain.holiday.HolidayKind
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRuleValidator
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.ActionShapes
import de.jeanlucmakiola.clockula.ui.common.AdaptiveDialog
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIcon
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIconButton
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSectionHeader
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSubScaffold
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSurface
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSwitchRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextButton
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextField
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.common.MiuixHorizontalInset
import de.jeanlucmakiola.clockula.ui.common.RingtonePickerScreen
import de.jeanlucmakiola.clockula.ui.common.rememberAlarmTimeFormatter
import de.jeanlucmakiola.clockula.ui.common.rememberLocale
import de.jeanlucmakiola.clockula.ui.ring.AlarmRingActivity
import de.jeanlucmakiola.clockula.ui.shell.LocalLivePillInset
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalRepeatBlockColors
import de.jeanlucmakiola.clockula.ui.theme.miuixDisplayReadoutStyle
import de.jeanlucmakiola.floret.components.ActionButton
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.InlineTextField
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.components.positionOf
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

/** Which override picker is open. Null is "none"; the ringtone picker is the ViewModel's. */
private enum class OpenPicker { SCHEDULE_DATE, PAUSE, VIBRATE, VOLUME_RAMP, SNOOZE_LENGTH, SNOOZE_LIMIT, CHALLENGE }

/**
 * The alarm editor: every control writes at once, so there is no Save button,
 * no dirty state and no discard dialog — back is just back (M5 D22).
 */
@Composable
fun AlarmEditorScreen(
    onBack: () -> Unit,
    onOpenRepeatMode: () -> Unit = {},
    onOpenBlockEditor: () -> Unit = {},
    onOpenGlobalRules: () -> Unit = {},
    openTimePicker: Boolean = false,
    modifier: Modifier = Modifier,
    viewModel: AlarmEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker by viewModel.ringtonePicker.collectAsStateWithLifecycle()
    val previewPlaying by viewModel.previewPlaying.collectAsStateWithLifecycle()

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

    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        // Delete is refused while the alarm rings; its ring screen, with the
        // dismiss challenge, is the way out, as it is from the list's card.
        viewModel.openRingScreen.collect {
            context.startActivity(
                Intent(context, AlarmRingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    Box {
        AdaptiveSubScaffold(
            title = stringResource(R.string.editor_title),
            onBack = onBack,
            modifier = modifier,
            predictiveBack = true,
            actions = {
                if (state is AlarmEditorUiState.Editing) {
                    if (isMiuix) {
                        AdaptiveIconButton(
                            onClick = viewModel::onDelete,
                            modifier = Modifier.padding(end = 12.dp),
                        ) {
                            AdaptiveIcon(
                                imageVector = AppIcons.delete(),
                                contentDescription = stringResource(R.string.editor_delete),
                                tint = MiuixTheme.colorScheme.onBackground,
                            )
                        }
                    } else {
                        ActionButton(
                            icon = AppIcons.delete(),
                            contentDescription = stringResource(R.string.editor_delete),
                            onClick = viewModel::onDelete,
                            shape = ActionShapes.Delete,
                        )
                    }
                }
            },
        ) {
            val editing = state as? AlarmEditorUiState.Editing ?: return@AdaptiveSubScaffold
            AlarmEditorContent(
                editing = editing,
                viewModel = viewModel,
                onOpenRepeatMode = onOpenRepeatMode,
                onOpenBlockEditor = onOpenBlockEditor,
                onOpenGlobalRules = onOpenGlobalRules,
                openTimePicker = openTimePicker,
            )
        }
        AlarmSetChipBand(
            notice = viewModel.alarmSetNotice,
            onShown = viewModel::onAlarmSetNoticeShown,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = LocalLivePillInset.current),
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
    onOpenRepeatMode: () -> Unit,
    onOpenBlockEditor: () -> Unit,
    onOpenGlobalRules: () -> Unit,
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

    var previewOverrideTarget by remember { mutableStateOf<Pair<Int, PreviewOccurrence>?>(null) }

    AdaptiveSectionHeader(stringResource(R.string.editor_repeat))
    val showInlineDays = editing.repeatRule is RepeatRule.Weekly && editing.repeatRule.days.isRepeating
    val showBlockRow = editing.repeatRule is RepeatRule.Custom
    val repeatRows = 1 +
        (if (showInlineDays || showBlockRow) 1 else 0) +
        (if (editing.canSkipNext) 2 else 1)
    var rowIdx = 0
    AdaptiveGroupCard {
        AdaptiveRow(
            title = stringResource(R.string.editor_repeat),
            summary = repeatRuleSummaryText(editing.repeatRule),
            showArrow = true,
            position = positionOf(rowIdx++, repeatRows),
            onClick = onOpenRepeatMode,
        )
        if (showInlineDays) {
            RepeatDaySelector(
                repeatDays = editing.repeatDays,
                onDayToggled = viewModel::onDayToggled,
                position = positionOf(rowIdx++, repeatRows),
                embedded = LocalDesignStyle.current == DesignStyle.MIUIX,
            )
        } else if (showBlockRow) {
            val count = RepeatRuleValidator.countNodes((editing.repeatRule as RepeatRule.Custom).root)
            AdaptiveRow(
                title = stringResource(R.string.editor_repeat_edit_blocks),
                summary = stringResource(R.string.editor_repeat_blocks_summary, count),
                showArrow = true,
                position = positionOf(rowIdx++, repeatRows),
                onClick = onOpenBlockEditor,
            )
        }
        if (editing.canSkipNext) {
            AdaptiveRow(
                title = stringResource(R.string.editor_pause),
                summary = editing.pause?.let { pauseRangeText(it) }
                    ?: stringResource(R.string.editor_pause_none),
                showArrow = true,
                position = positionOf(rowIdx++, repeatRows),
                onClick = { openDatePicker(OpenPicker.PAUSE) },
            )
            AdaptiveSwitchRow(
                title = stringResource(R.string.editor_skip_next),
                summary = stringResource(R.string.editor_skip_next_summary),
                checked = editing.skipNextOccurrence,
                onCheckedChange = viewModel::onSkipNextChanged,
                position = positionOf(rowIdx, repeatRows),
            )
        } else {
            AdaptiveRow(
                title = stringResource(R.string.editor_schedule),
                summary = editing.scheduledDate?.let { scheduledDateText(it) }
                    ?: stringResource(R.string.editor_schedule_none),
                showArrow = true,
                position = positionOf(rowIdx, repeatRows),
                onClick = { openDatePicker(OpenPicker.SCHEDULE_DATE) },
            )
        }
    }

    Spacer(Modifier.height(10.dp))
    RepeatUpcomingPreviewCard(
        editing = editing,
        onTapOccurrence = { index, occ -> previewOverrideTarget = index to occ },
    )

    previewOverrideTarget?.let { (index, occ) ->
        val defaultOff = stringResource(R.string.holiday_default_manual_off)
        val defaultWork = stringResource(R.string.holiday_default_manual_work)
        val hasManualOverride = occ.dayStatus.source == de.jeanlucmakiola.clockula.domain.holiday.HolidaySource.MANUAL
        AdaptiveDialog(
            show = true,
            title = stringResource(R.string.editor_repeat_preview_override_title, occ.date.toString()),
            onDismissRequest = { previewOverrideTarget = null },
            confirmButton = {
                AdaptiveTextButton(
                    text = stringResource(android.R.string.cancel),
                    onClick = { previewOverrideTarget = null },
                )
            },
            content = {
                val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
                val optionBg = if (isMiuix) {
                    MiuixTheme.colorScheme.surfaceContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
                val optionFg = if (isMiuix) {
                    MiuixTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(optionBg)
                            .clickable {
                                viewModel.onQuickHolidayOverride(occ.date, HolidayKind.OFF_DAY, defaultOff)
                                previewOverrideTarget = null
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        AdaptiveText(
                            text = stringResource(R.string.editor_repeat_preview_mark_off),
                            color = optionFg,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(optionBg)
                            .clickable {
                                viewModel.onQuickHolidayOverride(occ.date, HolidayKind.WORK_DAY, defaultWork)
                                previewOverrideTarget = null
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        AdaptiveText(
                            text = stringResource(R.string.editor_repeat_preview_mark_work),
                            color = optionFg,
                        )
                    }
                    if (hasManualOverride) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(optionBg)
                                .clickable {
                                    viewModel.onClearHolidayOverride(occ.date)
                                    previewOverrideTarget = null
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            AdaptiveText(
                                text = stringResource(R.string.editor_repeat_preview_clear_override),
                                color = optionFg,
                            )
                        }
                    }
                    if (index == 0 && editing.canSkipNext && !editing.skipNextOccurrence) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(optionBg)
                                .clickable {
                                    viewModel.onSkipNextChanged(true)
                                    previewOverrideTarget = null
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            AdaptiveText(
                                text = stringResource(R.string.editor_repeat_preview_skip_next),
                                color = optionFg,
                            )
                        }
                    }
                }
            },
        )
    }

    AdaptiveSectionHeader(stringResource(R.string.editor_section_sound))
    AdaptiveGroupCard {
        SoundRow(editing = editing, position = positionOf(0, 3), onClick = viewModel::onOpenRingtonePicker)
        AdaptiveRow(
            title = stringResource(R.string.editor_vibrate),
            summary = overrideSummary(editing.vibrate.inherited, vibrateText(editing.vibrate.value)),
            position = positionOf(1, 3),
            showArrow = true,
            onClick = { openPicker = OpenPicker.VIBRATE },
        )
        AdaptiveRow(
            title = stringResource(R.string.editor_volume_ramp),
            summary = overrideSummary(
                editing.volumeRampSeconds.inherited,
                volumeRampText(editing.volumeRampSeconds.value),
            ),
            position = positionOf(2, 3),
            showArrow = true,
            onClick = { openPicker = OpenPicker.VOLUME_RAMP },
        )
    }

    AdaptiveSectionHeader(stringResource(R.string.editor_section_snooze))
    AdaptiveGroupCard {
        AdaptiveRow(
            title = stringResource(R.string.editor_snooze_length),
            summary = overrideSummary(
                editing.snoozeMinutes.inherited,
                snoozeMinutesText(editing.snoozeMinutes.value),
            ),
            position = positionOf(0, 3),
            showArrow = true,
            onClick = { openPicker = OpenPicker.SNOOZE_LENGTH },
        )
        AdaptiveRow(
            title = stringResource(R.string.editor_snooze_limit),
            summary = overrideSummary(
                editing.snoozeLimit.inherited,
                snoozeLimitText(editing.snoozeLimit.value),
            ),
            position = positionOf(1, 3),
            showArrow = true,
            onClick = { openPicker = OpenPicker.SNOOZE_LIMIT },
        )
        AdaptiveRow(
            title = stringResource(R.string.editor_dismiss_challenge),
            summary = overrideSummary(
                editing.dismissChallenge.inherited,
                challengeText(editing.dismissChallenge.value),
            ),
            position = positionOf(2, 3),
            showArrow = true,
            onClick = { openPicker = OpenPicker.CHALLENGE },
        )
    }

    AdaptiveSectionHeader(stringResource(R.string.global_rules_title))
    editing.disabledByGlobalRule?.let { ruleName ->
        val warnColors = LocalRepeatBlockColors.current
        AdaptiveSurface(
            position = Position.Alone,
            modifier = Modifier
                .padding(horizontal = if (LocalDesignStyle.current == DesignStyle.MIUIX) MiuixHorizontalInset else GroupedListInset)
                .padding(bottom = 8.dp),
            insideMargin = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = if (LocalDesignStyle.current == DesignStyle.MIUIX) {
                    Modifier
                } else {
                    Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                },
            ) {
                AdaptiveIcon(
                    imageVector = AppIcons.warning(),
                    contentDescription = null,
                    tint = warnColors.previewWarningOn,
                    modifier = Modifier.size(18.dp),
                )
                AdaptiveText(
                    text = stringResource(R.string.editor_disabled_by_global_rule, ruleName),
                    color = warnColors.previewWarningOn,
                )
            }
        }
    }
    AdaptiveGroupCard {
        AdaptiveSwitchRow(
            title = stringResource(R.string.editor_use_global_rules),
            summary = stringResource(R.string.editor_use_global_rules_summary),
            checked = editing.useGlobalRules,
            onCheckedChange = viewModel::onUseGlobalRulesChanged,
            position = Position.Top,
        )
        AdaptiveRow(
            title = stringResource(R.string.editor_open_global_rules),
            summary = stringResource(R.string.settings_global_rules_summary),
            leading = { AdaptiveIcon(AppIcons.ruleBlocks(), contentDescription = null) },
            position = Position.Bottom,
            showArrow = true,
            onClick = onOpenGlobalRules,
        )
    }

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
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val formatTime = rememberAlarmTimeFormatter()
    AdaptiveSurface(
        position = Position.Alone,
        modifier = modifier.padding(horizontal = if (isMiuix) MiuixHorizontalInset else GroupedListInset),
        onClick = onClick,
    ) {
        AdaptiveText(
            text = formatTime(time),
            style = if (isMiuix) miuixDisplayReadoutStyle() else MaterialTheme.typography.displayMedium,
            fontWeight = if (isMiuix) FontWeight.Light else FontWeight.Bold,
            color = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
        )
    }
}

@Composable
private fun LabelField(label: String, onLabelTyped: (String) -> Unit, modifier: Modifier = Modifier) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    if (isMiuix) {
        Box(modifier = modifier.padding(horizontal = MiuixHorizontalInset)) {
            AdaptiveTextField(
                value = label,
                onValueChange = onLabelTyped,
                label = stringResource(R.string.editor_label_placeholder),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    } else {
        AdaptiveSurface(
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
    AdaptiveRow(
        title = stringResource(R.string.editor_ringtone),
        summary = (listOf(overrideSummary(ringtone.inherited, value)) + disclosures)
            .joinToString("\n"),
        position = position,
        showArrow = true,
        onClick = onClick,
    )
}

@Composable
private fun RepeatUpcomingPreviewCard(
    editing: AlarmEditorUiState.Editing,
    onTapOccurrence: (Int, PreviewOccurrence) -> Unit,
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val locale = rememberLocale()
    val blockColors = LocalRepeatBlockColors.current
    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val hasWarning = editing.noMatchWarning || editing.missingHolidayYears.isNotEmpty()
    val primaryColor = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface
    val mutedColor = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant
    val accentColor = if (isMiuix) MiuixTheme.colorScheme.primary else MaterialTheme.colorScheme.primary
    val errColor = if (isMiuix) MiuixTheme.colorScheme.error else MaterialTheme.colorScheme.error

    AdaptiveSurface(
        position = Position.Alone,
        modifier = Modifier.padding(horizontal = if (isMiuix) MiuixHorizontalInset else GroupedListInset),
        insideMargin = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .let { if (isMiuix) it else it.padding(horizontal = 20.dp, vertical = 14.dp) },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AdaptiveText(
                text = stringResource(R.string.editor_repeat_preview_title),
                style = if (isMiuix) MiuixTheme.textStyles.headline1 else MaterialTheme.typography.titleSmall,
                color = primaryColor,
            )
            if (editing.noMatchWarning) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AdaptiveIcon(
                        imageVector = AppIcons.warning(),
                        contentDescription = null,
                        tint = blockColors.previewWarningOn,
                        modifier = Modifier.size(18.dp),
                    )
                    AdaptiveText(
                        text = stringResource(R.string.editor_repeat_preview_empty),
                        style = if (isMiuix) MiuixTheme.textStyles.footnote1 else MaterialTheme.typography.bodySmall,
                        color = blockColors.previewWarningOn,
                    )
                }
            } else {
                AdaptiveText(
                    text = stringResource(R.string.editor_repeat_preview_hint),
                    style = if (isMiuix) MiuixTheme.textStyles.footnote1 else MaterialTheme.typography.bodySmall,
                    color = mutedColor,
                )
                editing.upcomingPreview.forEachIndexed { index, occ ->
                    val dow = occ.date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
                    val statusSuffix = buildList {
                        occ.dayStatus.holidayName?.let { add(it) }
                        if (occ.dayStatus.source != null) add(holidaySourceLabel(occ.dayStatus.source))
                        if (occ.isSkipped) add(stringResource(R.string.editor_repeat_preview_skipped))
                    }.joinToString(" · ")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onTapOccurrence(index, occ) }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AdaptiveText(
                            text = "${occ.date.format(dateFormatter)} ($dow)",
                            style = if (isMiuix) MiuixTheme.textStyles.body2 else MaterialTheme.typography.bodyMedium,
                            color = primaryColor,
                        )
                        if (statusSuffix.isNotEmpty()) {
                            AdaptiveText(
                                text = statusSuffix,
                                style = if (isMiuix) MiuixTheme.textStyles.footnote2 else MaterialTheme.typography.labelSmall,
                                color = if (occ.isSkipped) errColor else accentColor,
                            )
                        }
                    }
                }
            }
            if (editing.missingHolidayYears.isNotEmpty() && hasWarning) {
                AdaptiveText(
                    text = stringResource(
                        R.string.editor_repeat_missing_years,
                        editing.missingHolidayYears.joinToString(", "),
                    ),
                    style = if (isMiuix) MiuixTheme.textStyles.footnote1 else MaterialTheme.typography.bodySmall,
                    color = errColor,
                )
            }
        }
    }
}
