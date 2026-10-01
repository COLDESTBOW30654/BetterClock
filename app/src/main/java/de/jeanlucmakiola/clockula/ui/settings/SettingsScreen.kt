package de.jeanlucmakiola.clockula.ui.settings

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.Ringtones
import de.jeanlucmakiola.clockula.domain.timer.TimerPresets
import de.jeanlucmakiola.clockula.ui.alarms.DismissChallengePicker
import de.jeanlucmakiola.clockula.ui.alarms.SnoozeLengthPicker
import de.jeanlucmakiola.clockula.ui.alarms.SnoozeLimitPicker
import de.jeanlucmakiola.clockula.ui.alarms.VibratePicker
import de.jeanlucmakiola.clockula.ui.alarms.VolumeRampPicker
import de.jeanlucmakiola.clockula.ui.alarms.challengeText
import de.jeanlucmakiola.clockula.ui.alarms.snoozeLimitText
import de.jeanlucmakiola.clockula.ui.alarms.snoozeMinutesText
import de.jeanlucmakiola.clockula.ui.alarms.vibrateText
import de.jeanlucmakiola.clockula.ui.alarms.volumeRampText
import de.jeanlucmakiola.clockula.ui.common.RingtonePickerScreen
import de.jeanlucmakiola.clockula.ui.worldclock.ZonePickerScreen
import de.jeanlucmakiola.floret.components.AboutCard
import de.jeanlucmakiola.floret.components.AboutLink
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.GroupedSectionHeader
import de.jeanlucmakiola.floret.components.LanguagePickerRow
import de.jeanlucmakiola.floret.components.OptionPicker
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.components.positionOf
import de.jeanlucmakiola.floret.crash.CrashReportDialog
import de.jeanlucmakiola.floret.crash.CrashReporter
import de.jeanlucmakiola.floret.crash.openIssueTracker
import de.jeanlucmakiola.floret.crash.submitCrashReport
import de.jeanlucmakiola.floret.prefs.ThemeMode
import kotlin.time.Duration

/** Which of the alarm-default pickers is open. Mirrors [de.jeanlucmakiola.clockula.ui.alarms.AlarmEditorScreen]'s shape. */
private enum class OpenAlarmPicker { VIBRATE, VOLUME_RAMP, SNOOZE_LENGTH, SNOOZE_LIMIT, CHALLENGE }

private const val AUDIO_MIME = "audio/*"

/**
 * The settings hub: appearance, the alarm/timer/clock defaults every new alarm
 * or timer inherits, the reliability and backup sub-screens, and help. Every
 * control writes at once — there is no Save button here either (M5 D22).
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenSelfCheck: () -> Unit,
    onOpenBackup: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ringtonePicker by viewModel.ringtonePicker.collectAsStateWithLifecycle()
    val zonePicker by viewModel.zonePicker.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var openAlarmPicker by rememberSaveable { mutableStateOf<OpenAlarmPicker?>(null) }
    var themePickerOpen by rememberSaveable { mutableStateOf(false) }
    var timerDurationPickerOpen by rememberSaveable { mutableStateOf(false) }
    var pendingCrashReport by remember { mutableStateOf(CrashReporter.pendingReport(context)) }
    var showCrashDialog by rememberSaveable { mutableStateOf(false) }

    // Registered unconditionally, for the same reason the alarm editor's is
    // (M5 D20): the picker's open flag is ViewModel state that does not
    // survive process death.
    val pickDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> viewModel.onDocumentPicked(uri?.toString()) }

    val loaded = state as? SettingsUiState.Loaded

    CollapsingScaffold(title = stringResource(R.string.settings_title), onBack = onBack, modifier = modifier) {
        AboutCard(
            logo = { Icon(Icons.Rounded.Alarm, contentDescription = null) },
            appName = stringResource(R.string.app_name),
            author = stringResource(R.string.settings_author),
            primaryLinks = listOf(
                AboutLink(
                    icon = Icons.Rounded.Code,
                    label = stringResource(R.string.settings_source),
                    url = stringResource(R.string.settings_source_url),
                ),
            ),
        )

        if (loaded != null) {
            GroupedSectionHeader(stringResource(R.string.settings_section_appearance))
            GroupedRow(
                title = stringResource(R.string.settings_theme),
                summary = themeModeLabel(loaded.appearance.themeMode),
                position = positionOf(0, if (dynamicColorSupported) 3 else 2),
                leading = { Icon(Icons.Rounded.Palette, contentDescription = null) },
                onClick = { themePickerOpen = true },
            )
            if (dynamicColorSupported) {
                GroupedRow(
                    title = stringResource(R.string.settings_dynamic_color),
                    position = positionOf(1, 3),
                    trailing = {
                        Switch(
                            checked = loaded.appearance.dynamicColor,
                            onCheckedChange = viewModel::onDynamicColorChanged,
                        )
                    },
                    onClick = { viewModel.onDynamicColorChanged(!loaded.appearance.dynamicColor) },
                )
            }
            LanguagePickerRow(
                position = Position.Bottom,
                title = stringResource(R.string.settings_language),
                autoLabel = stringResource(R.string.settings_language_auto),
                localesConfig = R.xml.locales_config,
                leading = { Icon(Icons.Rounded.Language, contentDescription = null) },
            )

            GroupedSectionHeader(stringResource(R.string.settings_section_alarm_defaults))
            GroupedRow(
                title = stringResource(R.string.editor_ringtone),
                summary = ringtoneSummary(loaded.defaults.alarmRingtoneUri),
                position = positionOf(0, 6),
                onClick = { viewModel.onOpenRingtonePicker(DefaultRingtoneKind.ALARM) },
            )
            GroupedRow(
                title = stringResource(R.string.editor_vibrate),
                summary = vibrateText(loaded.defaults.vibrate),
                position = positionOf(1, 6),
                onClick = { openAlarmPicker = OpenAlarmPicker.VIBRATE },
            )
            GroupedRow(
                title = stringResource(R.string.editor_volume_ramp),
                summary = volumeRampText(loaded.defaults.volumeRampSeconds),
                position = positionOf(2, 6),
                onClick = { openAlarmPicker = OpenAlarmPicker.VOLUME_RAMP },
            )
            GroupedRow(
                title = stringResource(R.string.editor_snooze_length),
                summary = snoozeMinutesText(loaded.defaults.snoozeMinutes),
                position = positionOf(3, 6),
                onClick = { openAlarmPicker = OpenAlarmPicker.SNOOZE_LENGTH },
            )
            GroupedRow(
                title = stringResource(R.string.editor_snooze_limit),
                summary = snoozeLimitText(loaded.defaults.snoozeLimit),
                position = positionOf(4, 6),
                onClick = { openAlarmPicker = OpenAlarmPicker.SNOOZE_LIMIT },
            )
            GroupedRow(
                title = stringResource(R.string.editor_dismiss_challenge),
                summary = challengeText(loaded.defaults.dismissChallenge),
                position = positionOf(5, 6),
                onClick = { openAlarmPicker = OpenAlarmPicker.CHALLENGE },
            )

            GroupedSectionHeader(stringResource(R.string.settings_section_timer_defaults))
            GroupedRow(
                title = stringResource(R.string.editor_ringtone),
                summary = ringtoneSummary(loaded.defaults.timerRingtoneUri),
                position = positionOf(0, 2),
                leading = { Icon(Icons.Rounded.Timer, contentDescription = null) },
                onClick = { viewModel.onOpenRingtonePicker(DefaultRingtoneKind.TIMER) },
            )
            GroupedRow(
                title = stringResource(R.string.settings_timer_duration),
                summary = durationMinutesText(loaded.defaults.timerDuration),
                position = positionOf(1, 2),
                onClick = { timerDurationPickerOpen = true },
            )

            GroupedSectionHeader(stringResource(R.string.settings_section_clock))
            GroupedRow(
                title = stringResource(R.string.settings_home_zone),
                summary = loaded.defaults.homeZoneId ?: stringResource(R.string.zone_picker_device_zone),
                position = Position.Alone,
                leading = { Icon(Icons.Rounded.Public, contentDescription = null) },
                onClick = viewModel::onOpenHomeZonePicker,
            )
        }

        GroupedSectionHeader(stringResource(R.string.settings_section_reliability))
        GroupedRow(
            title = stringResource(R.string.settings_self_check),
            summary = selfCheckSummary(loaded?.selfCheckProblemCount),
            position = Position.Alone,
            leading = { Icon(Icons.Rounded.AccessTime, contentDescription = null) },
            onClick = onOpenSelfCheck,
        )

        GroupedSectionHeader(stringResource(R.string.settings_section_data))
        GroupedRow(
            title = stringResource(R.string.settings_backup),
            summary = stringResource(R.string.settings_backup_summary),
            position = Position.Alone,
            onClick = onOpenBackup,
        )

        GroupedSectionHeader(stringResource(R.string.settings_section_help))
        val helpRows = if (pendingCrashReport != null) 3 else 2
        GroupedRow(
            title = stringResource(R.string.settings_report_issue),
            position = positionOf(0, helpRows),
            leading = { Icon(Icons.Rounded.BugReport, contentDescription = null) },
            onClick = { openIssueTracker(context) },
        )
        if (pendingCrashReport != null) {
            GroupedRow(
                title = stringResource(R.string.settings_send_crash_report),
                position = positionOf(1, helpRows),
                leading = { Icon(Icons.Rounded.Send, contentDescription = null) },
                onClick = { showCrashDialog = true },
            )
        }
        GroupedRow(
            title = stringResource(R.string.settings_version),
            summary = appVersionName(),
            position = positionOf(helpRows - 1, helpRows),
            leading = { Icon(Icons.Rounded.Info, contentDescription = null) },
        )
    }

    if (loaded != null && themePickerOpen) {
        OptionPicker(
            title = stringResource(R.string.settings_theme),
            options = ThemeMode.entries.toList(),
            selected = loaded.appearance.themeMode,
            label = { themeModeLabel(it) },
            onSelect = viewModel::onThemeModeSelected,
            onDismiss = { themePickerOpen = false },
        )
    }

    if (loaded != null && timerDurationPickerOpen) {
        OptionPicker(
            title = stringResource(R.string.settings_timer_duration),
            options = TimerPresets.BUILT_IN,
            selected = loaded.defaults.timerDuration,
            label = { durationMinutesText(it) },
            onSelect = viewModel::onTimerDurationChanged,
            onDismiss = { timerDurationPickerOpen = false },
        )
    }

    if (loaded != null) {
        when (openAlarmPicker) {
            null -> Unit
            OpenAlarmPicker.VIBRATE -> VibratePicker(
                stored = loaded.defaults.vibrate,
                default = loaded.defaults.vibrate,
                includeAppDefault = false,
                onSelect = { viewModel.onVibrateChanged(it ?: loaded.defaults.vibrate) },
                onDismiss = { openAlarmPicker = null },
            )
            OpenAlarmPicker.VOLUME_RAMP -> VolumeRampPicker(
                stored = loaded.defaults.volumeRampSeconds,
                default = loaded.defaults.volumeRampSeconds,
                includeAppDefault = false,
                onSelect = { viewModel.onVolumeRampChanged(it ?: loaded.defaults.volumeRampSeconds) },
                onDismiss = { openAlarmPicker = null },
            )
            OpenAlarmPicker.SNOOZE_LENGTH -> SnoozeLengthPicker(
                stored = loaded.defaults.snoozeMinutes,
                default = loaded.defaults.snoozeMinutes,
                includeAppDefault = false,
                onSelect = { viewModel.onSnoozeMinutesChanged(it ?: loaded.defaults.snoozeMinutes) },
                onDismiss = { openAlarmPicker = null },
            )
            OpenAlarmPicker.SNOOZE_LIMIT -> SnoozeLimitPicker(
                stored = loaded.defaults.snoozeLimit,
                default = loaded.defaults.snoozeLimit,
                includeAppDefault = false,
                onSelect = { viewModel.onSnoozeLimitChanged(it ?: loaded.defaults.snoozeLimit) },
                onDismiss = { openAlarmPicker = null },
            )
            OpenAlarmPicker.CHALLENGE -> DismissChallengePicker(
                stored = loaded.defaults.dismissChallenge,
                default = loaded.defaults.dismissChallenge,
                includeAppDefault = false,
                onSelect = { viewModel.onDismissChallengeChanged(it ?: loaded.defaults.dismissChallenge) },
                onDismiss = { openAlarmPicker = null },
            )
        }
    }

    ringtonePicker?.let { (_, pickerState) ->
        RingtonePickerScreen(
            state = pickerState,
            defaultUri = null,
            appDefaultLabel = stringResource(R.string.ringtone_device_default),
            onChoose = viewModel::onRingtoneChosen,
            onPreview = viewModel::onPreview,
            onPickFile = { pickDocument.launch(arrayOf(AUDIO_MIME)) },
            onDismiss = viewModel::onCloseRingtonePicker,
        )
    }

    zonePicker?.let { open ->
        ZonePickerScreen(
            state = open,
            onQueryChange = viewModel::onZoneQueryChanged,
            onPickZone = viewModel::onHomeZonePicked,
            onPickDeviceZone = viewModel::onHomeDeviceZonePicked,
            onDismiss = viewModel::onDismissZonePicker,
        )
    }

    if (showCrashDialog) {
        val report = pendingCrashReport
        if (report == null) {
            showCrashDialog = false
        } else {
            CrashReportDialog(
                report = report,
                onSend = {
                    submitCrashReport(context, report)
                    CrashReporter.clearReport(context)
                    pendingCrashReport = null
                    showCrashDialog = false
                },
                onDismiss = { showCrashDialog = false },
            )
        }
    }
}

private val dynamicColorSupported: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
private fun themeModeLabel(mode: ThemeMode): String = stringResource(
    when (mode) {
        ThemeMode.SYSTEM -> R.string.settings_theme_system
        ThemeMode.LIGHT -> R.string.settings_theme_light
        ThemeMode.DARK -> R.string.settings_theme_dark
    },
)

/** Null while the one-off read is in flight; otherwise the plain-language count. */
@Composable
private fun selfCheckSummary(problemCount: Int?): String = when {
    problemCount == null -> stringResource(R.string.settings_self_check_summary)
    problemCount == 0 -> stringResource(R.string.settings_self_check_all_clear)
    else -> pluralStringResource(R.plurals.settings_self_check_problems, problemCount, problemCount)
}

@Composable
private fun ringtoneSummary(uri: String?): String = when {
    uri == null -> stringResource(R.string.ringtone_device_default)
    Ringtones.isSilent(uri) -> stringResource(R.string.ringtone_silent)
    else -> stringResource(R.string.settings_ringtone_custom)
}

@Composable
private fun durationMinutesText(duration: Duration): String {
    val minutes = duration.inWholeMinutes.toInt()
    return pluralStringResource(R.plurals.settings_duration_minutes, minutes, minutes)
}

@Composable
private fun appVersionName(): String {
    val context = LocalContext.current
    val versionName = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "?"
    }
    return stringResource(R.string.settings_version_value, versionName)
}
