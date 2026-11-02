package de.jeanlucmakiola.clockula.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.Ringtones
import de.jeanlucmakiola.clockula.ui.common.RingtonePickerScreen
import de.jeanlucmakiola.clockula.ui.worldclock.ZonePickerScreen
import de.jeanlucmakiola.floret.components.AboutCard
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.GroupedSectionHeader
import de.jeanlucmakiola.floret.components.LanguagePickerRow
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.crash.CrashReportDialog
import de.jeanlucmakiola.floret.crash.CrashReporter
import de.jeanlucmakiola.floret.crash.openIssueTracker
import de.jeanlucmakiola.floret.crash.submitCrashReport
import de.jeanlucmakiola.floret.identity.predictiveBackExit
import de.jeanlucmakiola.floret.identity.rememberReduceMotion

/** The settings sub-screens reached from the hub's category rows. */
private enum class SettingsSection { Appearance, Alarms, Timers, Clock }

private const val AUDIO_MIME = "audio/*"

/**
 * Settings, structured (after Calendula and Agendula) as a category hub with
 * sliding sub-screens, each in its own file. Self-check and Backup are their
 * own navigation destinations, opened through [onOpenSelfCheck] and
 * [onOpenBackup]. Every control writes at once — there is no Save button here
 * either (M5 D22).
 *
 * This file owns the hub, the section enum, and the two ViewModel-driven
 * pickers (ringtone, home zone) that sub-screens open.
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenSelfCheck: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenBedtime: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ringtonePicker by viewModel.ringtonePicker.collectAsStateWithLifecycle()
    val previewPlaying by viewModel.previewPlaying.collectAsStateWithLifecycle()
    val zonePicker by viewModel.zonePicker.collectAsStateWithLifecycle()
    var section by rememberSaveable { mutableStateOf<SettingsSection?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    // The hub's problem count, re-read on return from the self-check screen or
    // from a system settings page it sent the user to.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshSelfCheck()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Registered unconditionally, for the same reason the alarm editor's is
    // (M5 D20): the picker's open flag is ViewModel state that does not
    // survive process death.
    val pickDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> viewModel.onDocumentPicked(uri?.toString()) }

    val loaded = state as? SettingsUiState.Loaded

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        SettingsHub(
            selfCheckProblemCount = loaded?.selfCheckProblemCount,
            onBack = onBack,
            onOpenSection = { section = it },
            onOpenSelfCheck = onOpenSelfCheck,
            onOpenBackup = onOpenBackup,
            onOpenBedtime = onOpenBedtime,
        )

        if (loaded != null) {
            val appearanceOpen = section == SettingsSection.Appearance
            SlideInSection(visible = appearanceOpen) {
                AppearanceScreen(state = loaded, viewModel = viewModel, onBack = { section = null }, visible = appearanceOpen)
            }
            val alarmsOpen = section == SettingsSection.Alarms
            SlideInSection(visible = alarmsOpen) {
                AlarmDefaultsScreen(state = loaded, viewModel = viewModel, onBack = { section = null }, visible = alarmsOpen)
            }
            val timersOpen = section == SettingsSection.Timers
            SlideInSection(visible = timersOpen) {
                TimerDefaultsScreen(state = loaded, viewModel = viewModel, onBack = { section = null }, visible = timersOpen)
            }
            val clockOpen = section == SettingsSection.Clock
            SlideInSection(visible = clockOpen) {
                ClockSettingsScreen(state = loaded, viewModel = viewModel, onBack = { section = null }, visible = clockOpen)
            }
        }
    }

    ringtonePicker?.let { (_, pickerState) ->
        RingtonePickerScreen(
            state = pickerState,
            defaultUri = null,
            appDefaultLabel = stringResource(R.string.ringtone_device_default),
            onChoose = viewModel::onRingtoneChosen,
            playingUri = previewPlaying,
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
}

/**
 * A sub-screen layered over the hub, with Calendula's overlay motion: it slides
 * in on the motion scheme's spring and leaves from its predictive-back preview.
 * Inside it, back (button or gesture) returns to the hub rather than popping
 * the whole Settings destination; the sub-screen's scaffold takes it.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SlideInSection(visible: Boolean, content: @Composable () -> Unit) {
    val slideSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    // Reduced motion fades it in, as predictiveBackExit already fades it out.
    val enter = if (rememberReduceMotion()) fadeIn() else slideInHorizontally(slideSpec) { it } + fadeIn()
    AnimatedVisibility(
        visible = visible,
        enter = enter,
        exit = predictiveBackExit(),
    ) { content() }
}

// ---------------------------------------------------------------------------
// Hub
// ---------------------------------------------------------------------------

/**
 * Five named groups of category rows, after Calendula's hub: look & behaviour,
 * sleep, data, app, and a foot of reference links. Source, licence and privacy sit in that
 * last group rather than as buttons inside the About card — they are reference
 * material, and the card is the app's identity.
 */
@Composable
private fun SettingsHub(
    selfCheckProblemCount: Int?,
    onBack: () -> Unit,
    onOpenSection: (SettingsSection) -> Unit,
    onOpenSelfCheck: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenBedtime: () -> Unit,
) {
    CollapsingScaffold(title = stringResource(R.string.settings_title), onBack = onBack) {
        // Card and support row are one grouped block, so the call to action
        // continues the container instead of sitting inside it as a button.
        Box(Modifier.padding(horizontal = GroupedListInset)) { AboutCard() }
        SupportRow()
        Spacer(Modifier.height(16.dp))

        // Each group cycles its chip accents so no two rows in it look alike
        // (see [ChipAccent]).
        GroupedSectionHeader(stringResource(R.string.settings_group_look))
        GroupedRow(
            title = stringResource(R.string.settings_section_appearance),
            summary = stringResource(R.string.settings_appearance_subtitle),
            position = Position.Top,
            leading = { CategoryIcon(Icons.Default.Palette, ChipAccent.Secondary) },
            onClick = { onOpenSection(SettingsSection.Appearance) },
        )
        GroupedRow(
            title = stringResource(R.string.settings_section_alarms),
            summary = stringResource(R.string.settings_alarms_subtitle),
            position = Position.Middle,
            leading = { CategoryIcon(Icons.Default.Alarm, ChipAccent.Primary) },
            onClick = { onOpenSection(SettingsSection.Alarms) },
        )
        GroupedRow(
            title = stringResource(R.string.settings_section_timers),
            summary = stringResource(R.string.settings_timers_subtitle),
            position = Position.Middle,
            leading = { CategoryIcon(Icons.Default.Timer, ChipAccent.Tertiary) },
            onClick = { onOpenSection(SettingsSection.Timers) },
        )
        GroupedRow(
            title = stringResource(R.string.settings_section_clock),
            summary = stringResource(R.string.settings_clock_subtitle),
            position = Position.Bottom,
            leading = { CategoryIcon(Icons.Default.Public, ChipAccent.Neutral) },
            onClick = { onOpenSection(SettingsSection.Clock) },
        )

        // Opt-in and its own destination (issue #1): a Do Not Disturb mode,
        // not a default every alarm inherits, so not one of the rows above.
        Spacer(Modifier.height(8.dp))
        GroupedSectionHeader(stringResource(R.string.settings_group_sleep))
        GroupedRow(
            title = stringResource(R.string.bedtime_title),
            summary = stringResource(R.string.settings_bedtime_summary),
            position = Position.Alone,
            leading = { CategoryIcon(Icons.Default.Bedtime, ChipAccent.Tertiary) },
            onClick = onOpenBedtime,
        )

        Spacer(Modifier.height(8.dp))
        GroupedSectionHeader(stringResource(R.string.settings_group_data))
        GroupedRow(
            title = stringResource(R.string.settings_backup),
            summary = stringResource(R.string.settings_backup_summary),
            position = Position.Alone,
            leading = { CategoryIcon(Icons.Default.Backup, ChipAccent.Secondary) },
            onClick = onOpenBackup,
        )

        Spacer(Modifier.height(8.dp))
        GroupedSectionHeader(stringResource(R.string.settings_group_app))
        GroupedRow(
            title = stringResource(R.string.settings_self_check),
            summary = selfCheckSummary(selfCheckProblemCount),
            position = Position.Top,
            leading = { CategoryIcon(Icons.Default.HealthAndSafety, ChipAccent.Tertiary) },
            onClick = onOpenSelfCheck,
        )
        LanguagePickerRow(
            position = Position.Middle,
            title = stringResource(R.string.settings_language),
            autoLabel = stringResource(R.string.settings_language_auto),
            localesConfig = R.xml.locales_config,
            leading = { CategoryIcon(Icons.Default.Language, ChipAccent.Secondary) },
        )
        ReportProblemRow(position = Position.Bottom)

        // Source and licence sit at the bottom as reference material rather
        // than inside the About card.
        Spacer(Modifier.height(8.dp))
        GroupedSectionHeader(stringResource(R.string.settings_group_about))
        AboutLinkRow(
            label = stringResource(R.string.settings_about_source),
            url = stringResource(R.string.about_source_url),
            icon = ImageVector.vectorResource(R.drawable.ic_codeberg),
            position = Position.Top,
        )
        AboutLinkRow(
            label = stringResource(R.string.settings_translate),
            url = stringResource(R.string.about_translate_url),
            icon = Icons.Default.Translate,
            position = Position.Middle,
        )
        AboutLinkRow(
            label = stringResource(R.string.settings_license),
            url = stringResource(R.string.about_license_url),
            icon = Icons.Default.Gavel,
            position = Position.Middle,
        )
        AboutLinkRow(
            label = stringResource(R.string.settings_privacy),
            url = stringResource(R.string.about_privacy_url),
            icon = Icons.Default.PrivacyTip,
            position = Position.Bottom,
        )

        AppVersionText()
    }
}

@Composable
private fun AboutCard() {
    // Layout lives in floret-kit (components.AboutCard); Clockula supplies its
    // own logo and author. Support is the [SupportRow] joined below.
    AboutCard(
        logo = { AppLogo() },
        appName = stringResource(R.string.app_brand_name),
        author = stringResource(R.string.settings_about_author),
        primaryLinks = emptyList(),
        position = Position.Top,
    )
}

/** "Support development", as the closing row of the About card's group. */
@Composable
private fun SupportRow() {
    val context = LocalContext.current
    val url = stringResource(R.string.about_support_url)
    GroupedRow(
        title = stringResource(R.string.settings_about_support),
        position = Position.Bottom,
        leading = { CategoryIcon(Icons.Default.Favorite, ChipAccent.Primary) },
        onClick = { openUrl(context, url) },
    )
}

/**
 * One reference link at the foot of the hub (source, licence, privacy). The
 * privacy policy has to stay reachable from inside the app, not only from the
 * store listing.
 */
@Composable
private fun AboutLinkRow(label: String, url: String, icon: ImageVector, position: Position) {
    val context = LocalContext.current
    GroupedRow(
        title = label,
        position = position,
        leading = { CategoryIcon(icon, ChipAccent.Neutral) },
        onClick = { openUrl(context, url) },
    )
}

/**
 * Opens the project's issue tracker to report a problem. If a crash report was
 * captured (and not yet sent), it surfaces that report first via the same
 * dialog the next-launch prompt uses; otherwise it opens the issue template
 * chooser. No data leaves the device until the user submits the issue.
 */
@Composable
private fun ReportProblemRow(position: Position) {
    val context = LocalContext.current
    var report by remember { mutableStateOf<String?>(null) }

    GroupedRow(
        title = stringResource(R.string.settings_report_problem),
        summary = stringResource(R.string.settings_report_problem_hint),
        position = position,
        leading = { CategoryIcon(Icons.Default.BugReport, ChipAccent.Neutral) },
        onClick = {
            val pending = CrashReporter.pendingReport(context)
            if (pending != null) report = pending else openIssueTracker(context)
        },
    )

    report?.let { pending ->
        CrashReportDialog(
            report = pending,
            onSend = {
                submitCrashReport(context, pending)
                CrashReporter.clearReport(context)
                report = null
            },
            onDismiss = { report = null },
        )
    }
}

/** Null while the one-off read is in flight; otherwise the plain-language count. */
@Composable
private fun selfCheckSummary(problemCount: Int?): String = when {
    problemCount == null -> stringResource(R.string.settings_self_check_summary)
    problemCount == 0 -> stringResource(R.string.settings_self_check_all_clear)
    else -> pluralStringResource(R.plurals.settings_self_check_problems, problemCount, problemCount)
}

@Composable
internal fun ringtoneSummary(uri: String?): String = when {
    uri == null -> stringResource(R.string.ringtone_device_default)
    Ringtones.isSilent(uri) -> stringResource(R.string.ringtone_silent)
    Ringtones.isBundled(uri) -> stringResource(R.string.ringtone_timer_expired)
    else -> stringResource(R.string.settings_ringtone_custom)
}
