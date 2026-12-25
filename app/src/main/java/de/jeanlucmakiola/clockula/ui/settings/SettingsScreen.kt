package de.jeanlucmakiola.clockula.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.Ringtones
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.AdaptiveButton
import de.jeanlucmakiola.clockula.ui.common.AdaptiveDialog
import de.jeanlucmakiola.clockula.ui.common.AdaptiveOptionPicker
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextButton
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.common.RingtonePickerScreen
import de.jeanlucmakiola.clockula.ui.shell.LocalLivePillInset
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalSettingsHeroColors
import de.jeanlucmakiola.clockula.ui.worldclock.ZonePickerScreen
import de.jeanlucmakiola.floret.components.AboutCard
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.GroupedSectionHeader
import de.jeanlucmakiola.floret.components.LanguagePickerRow
import de.jeanlucmakiola.floret.components.OptionPicker
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.crash.CrashReportDialog
import de.jeanlucmakiola.floret.crash.CrashReporter
import de.jeanlucmakiola.floret.crash.openIssueTracker
import de.jeanlucmakiola.floret.crash.submitCrashReport
import de.jeanlucmakiola.floret.identity.predictiveBackExit
import de.jeanlucmakiola.floret.identity.rememberReduceMotion
import de.jeanlucmakiola.floret.locale.AppLanguage
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** The settings sub-screens reached from the hub's category rows. */
private enum class SettingsSection { Appearance, Alarms, Timers, Clock }

private const val AUDIO_MIME = "audio/*"

/**
 * 第 5 栏「设置」页面：
 * - `Miuix` 模式采用 HyperIsland 参考布局（居中渐变光晕头图、图标/应用名/版本、
 *   开发者卡片、分组圆角卡片、项目链接/本地更新日志/协议/隐私）。
 * - `MD3` 模式沿用原有 `CollapsingScaffold` / `AboutCard` / `GroupedRow` 布局。
 */
@Composable
fun SettingsScreen(
    onOpenSelfCheck: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenBedtime: () -> Unit,
    onOpenHolidays: () -> Unit = {},
    onOpenGlobalRules: () -> Unit = {},
    onOpenChangelog: () -> Unit,
    onOpenLicense: () -> Unit,
    onOpenPrivacy: () -> Unit,
    modifier: Modifier = Modifier,
    onSectionOpenChanged: (Boolean) -> Unit = {},
    onCheckForUpdates: (() -> Unit)? = null,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ringtonePicker by viewModel.ringtonePicker.collectAsStateWithLifecycle()
    val previewPlaying by viewModel.previewPlaying.collectAsStateWithLifecycle()
    val zonePicker by viewModel.zonePicker.collectAsStateWithLifecycle()
    var section by rememberSaveable { mutableStateOf<SettingsSection?>(null) }
    var showUpdateDialog by rememberSaveable { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX

    LaunchedEffect(section) { onSectionOpenChanged(section != null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshSelfCheck()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val pickDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> viewModel.onDocumentPicked(uri?.toString()) }

    val loaded = state as? SettingsUiState.Loaded
    val handleCheckUpdates = {
        if (onCheckForUpdates != null) onCheckForUpdates() else showUpdateDialog = true
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (isMiuix) MiuixTheme.colorScheme.background else MaterialTheme.colorScheme.surface),
    ) {
        if (isMiuix) {
            MiuixSettingsHub(
                selfCheckProblemCount = loaded?.selfCheckProblemCount,
                onOpenSection = { section = it },
                onOpenSelfCheck = onOpenSelfCheck,
                onOpenBackup = onOpenBackup,
                onOpenBedtime = onOpenBedtime,
                onCheckUpdates = handleCheckUpdates,
                onOpenChangelog = onOpenChangelog,
                onOpenLicense = onOpenLicense,
                onOpenPrivacy = onOpenPrivacy,
            )
        } else {
            Md3SettingsHub(
                selfCheckProblemCount = loaded?.selfCheckProblemCount,
                onOpenSection = { section = it },
                onOpenSelfCheck = onOpenSelfCheck,
                onOpenBackup = onOpenBackup,
                onOpenBedtime = onOpenBedtime,
                onCheckUpdates = handleCheckUpdates,
                onOpenChangelog = onOpenChangelog,
                onOpenLicense = onOpenLicense,
                onOpenPrivacy = onOpenPrivacy,
            )
        }

        if (loaded != null) {
            val appearanceOpen = section == SettingsSection.Appearance
            SlideInSection(visible = appearanceOpen) {
                AppearanceScreen(
                    state = loaded,
                    viewModel = viewModel,
                    onBack = { section = null },
                    visible = appearanceOpen,
                )
            }
            val alarmsOpen = section == SettingsSection.Alarms
            SlideInSection(visible = alarmsOpen) {
                AlarmDefaultsScreen(
                    state = loaded,
                    viewModel = viewModel,
                    onOpenHolidays = onOpenHolidays,
                    onOpenGlobalRules = onOpenGlobalRules,
                    onBack = { section = null },
                    visible = alarmsOpen,
                )
            }
            val timersOpen = section == SettingsSection.Timers
            SlideInSection(visible = timersOpen) {
                TimerDefaultsScreen(
                    state = loaded,
                    viewModel = viewModel,
                    onBack = { section = null },
                    visible = timersOpen,
                )
            }
            val clockOpen = section == SettingsSection.Clock
            SlideInSection(visible = clockOpen) {
                ClockSettingsScreen(
                    state = loaded,
                    viewModel = viewModel,
                    onBack = { section = null },
                    visible = clockOpen,
                )
            }
        }
    }

    if (showUpdateDialog) {
        UpdateReservedDialog(onDismiss = { showUpdateDialog = false })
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

@Composable
private fun UpdateReservedDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val (versionName, versionCode) = rememberAppVersionInfo()
    val versionDisplay = stringResource(R.string.settings_about_version_code, versionName, versionCode)
    val releasesUrl = stringResource(R.string.about_releases_url)

    AdaptiveDialog(
        show = true,
        title = stringResource(R.string.settings_check_updates_reserved_title),
        summary = stringResource(R.string.settings_check_updates_reserved_body, versionDisplay),
        onDismissRequest = onDismiss,
        dismissButton = {
            AdaptiveTextButton(
                text = stringResource(R.string.settings_check_updates_close),
                onClick = onDismiss,
            )
        },
        confirmButton = {
            AdaptiveButton(
                primary = true,
                onClick = {
                    openUrl(context, releasesUrl)
                    onDismiss()
                },
            ) {
                if (LocalDesignStyle.current == DesignStyle.MIUIX) {
                    MiuixText(
                        text = stringResource(R.string.settings_check_updates_open_releases),
                        style = MiuixTheme.textStyles.button,
                        color = MiuixTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(stringResource(R.string.settings_check_updates_open_releases))
                }
            }
        },
    )
}

@Composable
private fun SlideInSection(visible: Boolean, content: @Composable () -> Unit) {
    val slideSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val enter = if (rememberReduceMotion()) fadeIn() else slideInHorizontally(slideSpec) { it } + fadeIn()
    AnimatedVisibility(
        visible = visible,
        enter = enter,
        exit = predictiveBackExit(),
    ) { content() }
}

// ---------------------------------------------------------------------------
// Miuix Hub (HyperIsland-inspired layout)
// ---------------------------------------------------------------------------

@Composable
private fun MiuixSettingsHub(
    selfCheckProblemCount: Int?,
    onOpenSection: (SettingsSection) -> Unit,
    onOpenSelfCheck: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenBedtime: () -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenChangelog: () -> Unit,
    onOpenLicense: () -> Unit,
    onOpenPrivacy: () -> Unit,
) {
    val context = LocalContext.current
    val hero = LocalSettingsHeroColors.current
    val (versionName, versionCode) = rememberAppVersionInfo()
    val authorUrl = stringResource(R.string.about_author_url)
    val sourceUrl = stringResource(R.string.about_source_url)
    val bottomInset = LocalLivePillInset.current
    var pendingCrash by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()),
    ) {
        // 居中渐变光晕头图（自适应浅/深/纯黑及 Monet 主色，延伸至状态栏下方）。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to hero.topGlow,
                        0.55f to hero.midGlow,
                        1f to hero.bottomFade,
                    ),
                )
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 48.dp, bottom = 36.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AppLogo(size = 84.dp, cornerRadius = 22.dp)
                Spacer(Modifier.height(16.dp))
                MiuixText(
                    text = stringResource(R.string.app_name),
                    color = MiuixTheme.colorScheme.onBackground,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                MiuixText(
                    text = stringResource(R.string.settings_about_version_code, versionName, versionCode),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 16.dp),
        ) {
            val sectionTitleMargin = PaddingValues(start = 12.dp, top = 4.dp, bottom = 6.dp)
            // 开发者卡片
            SmallTitle(
                text = stringResource(R.string.settings_group_developer),
                insideMargin = sectionTitleMargin,
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(0.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { openUrl(context, authorUrl) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(MiuixTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        MiuixText(
                            text = "白",
                            color = MiuixTheme.colorScheme.onPrimaryContainer,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        MiuixText(
                            text = stringResource(R.string.settings_developer_name),
                            color = MiuixTheme.colorScheme.onSurface,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(2.dp))
                        MiuixText(
                            text = stringResource(R.string.about_author_handle),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 13.sp,
                        )
                    }
                    MiuixIcon(
                        imageVector = AppIcons.chevronRight(),
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            SmallTitle(
                text = stringResource(R.string.settings_group_look),
                insideMargin = sectionTitleMargin,
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(0.dp),
            ) {
                ArrowPreference(
                    title = stringResource(R.string.settings_section_appearance),
                    summary = stringResource(R.string.settings_appearance_subtitle),
                    startAction = { MiuixRowIcon(AppIcons.palette()) },
                    onClick = { onOpenSection(SettingsSection.Appearance) },
                )
                ArrowPreference(
                    title = stringResource(R.string.settings_section_alarms),
                    summary = stringResource(R.string.settings_alarms_subtitle),
                    startAction = { MiuixRowIcon(AppIcons.alarmSettings()) },
                    onClick = { onOpenSection(SettingsSection.Alarms) },
                )
                ArrowPreference(
                    title = stringResource(R.string.settings_section_timers),
                    summary = stringResource(R.string.settings_timers_subtitle),
                    startAction = { MiuixRowIcon(AppIcons.timerSettings()) },
                    onClick = { onOpenSection(SettingsSection.Timers) },
                )
                ArrowPreference(
                    title = stringResource(R.string.settings_section_clock),
                    summary = stringResource(R.string.settings_clock_subtitle),
                    startAction = { MiuixRowIcon(AppIcons.worldClockSettings()) },
                    onClick = { onOpenSection(SettingsSection.Clock) },
                )
            }

            Spacer(Modifier.height(14.dp))
            SmallTitle(
                text = stringResource(R.string.settings_group_app),
                insideMargin = sectionTitleMargin,
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(0.dp),
            ) {
                ArrowPreference(
                    title = stringResource(R.string.bedtime_title),
                    summary = stringResource(R.string.settings_bedtime_summary),
                    startAction = { MiuixRowIcon(AppIcons.bedtime()) },
                    onClick = onOpenBedtime,
                )
                ArrowPreference(
                    title = stringResource(R.string.settings_backup),
                    summary = stringResource(R.string.settings_backup_summary),
                    startAction = { MiuixRowIcon(AppIcons.backup()) },
                    onClick = onOpenBackup,
                )
                ArrowPreference(
                    title = stringResource(R.string.settings_self_check),
                    summary = selfCheckSummary(selfCheckProblemCount),
                    startAction = { MiuixRowIcon(AppIcons.healthSafety()) },
                    onClick = onOpenSelfCheck,
                )
                ArrowPreference(
                    title = stringResource(R.string.settings_check_updates),
                    startAction = { MiuixRowIcon(AppIcons.systemUpdate()) },
                    onClick = onCheckUpdates,
                )
                MiuixLanguagePreference(
                    title = stringResource(R.string.settings_language),
                    autoLabel = stringResource(R.string.settings_language_auto),
                    localesConfig = R.xml.locales_config,
                    startAction = { MiuixRowIcon(AppIcons.language()) },
                )
                ArrowPreference(
                    title = stringResource(R.string.settings_report_problem),
                    summary = stringResource(R.string.settings_report_problem_hint),
                    startAction = { MiuixRowIcon(AppIcons.bugReport()) },
                    onClick = {
                        val pending = CrashReporter.pendingReport(context)
                        if (pending != null) pendingCrash = pending else openIssueTracker(context)
                    },
                )
            }

            Spacer(Modifier.height(14.dp))
            SmallTitle(
                text = stringResource(R.string.settings_group_project),
                insideMargin = sectionTitleMargin,
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(0.dp),
            ) {
                MiuixExternalLinkRow(
                    title = stringResource(R.string.settings_about_github),
                    summary = stringResource(R.string.about_source_repo),
                    icon = ImageVector.vectorResource(R.drawable.ic_github),
                    onClick = { openUrl(context, sourceUrl) },
                )
                ArrowPreference(
                    title = stringResource(R.string.settings_changelog),
                    startAction = { MiuixRowIcon(AppIcons.history()) },
                    onClick = onOpenChangelog,
                )
                ArrowPreference(
                    title = stringResource(R.string.settings_license),
                    startAction = { MiuixRowIcon(AppIcons.gavel()) },
                    onClick = onOpenLicense,
                )
                ArrowPreference(
                    title = stringResource(R.string.settings_privacy),
                    startAction = { MiuixRowIcon(AppIcons.privacyTip()) },
                    onClick = onOpenPrivacy,
                )
            }

            Spacer(Modifier.height(bottomInset + 28.dp))
        }
    }

    pendingCrash?.let { pending ->
        CrashReportDialog(
            report = pending,
            onSend = {
                submitCrashReport(context, pending)
                CrashReporter.clearReport(context)
                pendingCrash = null
            },
            onDismiss = { pendingCrash = null },
        )
    }
}

@Composable
private fun MiuixRowIcon(icon: ImageVector) {
    MiuixIcon(
        imageVector = icon,
        contentDescription = null,
        tint = MiuixTheme.colorScheme.onSurface,
        modifier = Modifier
            .padding(end = 12.dp)
            .size(22.dp),
    )
}

@Composable
private fun MiuixLanguagePreference(
    title: String,
    autoLabel: String,
    localesConfig: Int,
    startAction: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val supported = remember { AppLanguage.supportedTags(context, localesConfig) }
    var current by remember { mutableStateOf(AppLanguage.currentTag(context, supported)) }
    var showDialog by remember { mutableStateOf(false) }
    val options = remember(supported) { listOf<String?>(null) + supported }
    val label: (String?) -> String = { tag -> tag?.let { AppLanguage.displayName(it) } ?: autoLabel }

    ArrowPreference(
        title = title,
        summary = label(current),
        startAction = startAction,
        onClick = { showDialog = true },
    )

    if (showDialog) {
        AdaptiveOptionPicker(
            title = title,
            options = options,
            selected = current,
            label = { label(it) },
            onSelect = {
                current = it
                AppLanguage.apply(context, it)
            },
            onDismiss = { showDialog = false },
        )
    }
}

@Composable
private fun MiuixExternalLinkRow(
    title: String,
    summary: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiuixRowIcon(icon)
        Column(modifier = Modifier.weight(1f)) {
            MiuixText(
                text = title,
                color = MiuixTheme.colorScheme.onSurface,
                style = MiuixTheme.textStyles.headline1,
            )
            MiuixText(
                text = summary,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.body2,
            )
        }
        MiuixIcon(
            imageVector = AppIcons.link(),
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
            modifier = Modifier.size(20.dp),
        )
    }
}

// ---------------------------------------------------------------------------
// MD3 Hub (preserved for MD3 design style)
// ---------------------------------------------------------------------------

@Composable
private fun Md3SettingsHub(
    selfCheckProblemCount: Int?,
    onOpenSection: (SettingsSection) -> Unit,
    onOpenSelfCheck: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenBedtime: () -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenChangelog: () -> Unit,
    onOpenLicense: () -> Unit,
    onOpenPrivacy: () -> Unit,
) {
    val context = LocalContext.current
    val pillInset = LocalLivePillInset.current
    val sourceUrl = stringResource(R.string.about_source_url)

    CollapsingScaffold(title = stringResource(R.string.settings_title)) {
        Box(Modifier.padding(horizontal = GroupedListInset)) { AboutCard() }
        Spacer(Modifier.height(16.dp))

        GroupedSectionHeader(stringResource(R.string.settings_group_look))
        GroupedRow(
            title = stringResource(R.string.settings_section_appearance),
            summary = stringResource(R.string.settings_appearance_subtitle),
            position = Position.Top,
            leading = { CategoryIcon(AppIcons.palette(), ChipAccent.Secondary) },
            onClick = { onOpenSection(SettingsSection.Appearance) },
        )
        GroupedRow(
            title = stringResource(R.string.settings_section_alarms),
            summary = stringResource(R.string.settings_alarms_subtitle),
            position = Position.Middle,
            leading = { CategoryIcon(AppIcons.alarmSettings(), ChipAccent.Primary) },
            onClick = { onOpenSection(SettingsSection.Alarms) },
        )
        GroupedRow(
            title = stringResource(R.string.settings_section_timers),
            summary = stringResource(R.string.settings_timers_subtitle),
            position = Position.Middle,
            leading = { CategoryIcon(AppIcons.timerSettings(), ChipAccent.Tertiary) },
            onClick = { onOpenSection(SettingsSection.Timers) },
        )
        GroupedRow(
            title = stringResource(R.string.settings_section_clock),
            summary = stringResource(R.string.settings_clock_subtitle),
            position = Position.Bottom,
            leading = { CategoryIcon(AppIcons.worldClockSettings(), ChipAccent.Neutral) },
            onClick = { onOpenSection(SettingsSection.Clock) },
        )

        Spacer(Modifier.height(8.dp))
        GroupedSectionHeader(stringResource(R.string.settings_group_sleep))
        GroupedRow(
            title = stringResource(R.string.bedtime_title),
            summary = stringResource(R.string.settings_bedtime_summary),
            position = Position.Alone,
            leading = { CategoryIcon(AppIcons.bedtime(), ChipAccent.Tertiary) },
            onClick = onOpenBedtime,
        )

        Spacer(Modifier.height(8.dp))
        GroupedSectionHeader(stringResource(R.string.settings_group_data))
        GroupedRow(
            title = stringResource(R.string.settings_backup),
            summary = stringResource(R.string.settings_backup_summary),
            position = Position.Alone,
            leading = { CategoryIcon(AppIcons.backup(), ChipAccent.Secondary) },
            onClick = onOpenBackup,
        )

        Spacer(Modifier.height(8.dp))
        GroupedSectionHeader(stringResource(R.string.settings_group_app))
        GroupedRow(
            title = stringResource(R.string.settings_self_check),
            summary = selfCheckSummary(selfCheckProblemCount),
            position = Position.Top,
            leading = { CategoryIcon(AppIcons.healthSafety(), ChipAccent.Tertiary) },
            onClick = onOpenSelfCheck,
        )
        GroupedRow(
            title = stringResource(R.string.settings_check_updates),
            position = Position.Middle,
            leading = { CategoryIcon(AppIcons.systemUpdate(), ChipAccent.Primary) },
            onClick = onCheckUpdates,
        )
        LanguagePickerRow(
            position = Position.Middle,
            title = stringResource(R.string.settings_language),
            autoLabel = stringResource(R.string.settings_language_auto),
            localesConfig = R.xml.locales_config,
            leading = { CategoryIcon(AppIcons.language(), ChipAccent.Secondary) },
        )
        ReportProblemRow(position = Position.Bottom)

        Spacer(Modifier.height(8.dp))
        GroupedSectionHeader(stringResource(R.string.settings_group_project))
        GroupedRow(
            title = stringResource(R.string.settings_about_github),
            summary = stringResource(R.string.about_source_repo),
            position = Position.Top,
            leading = { CategoryIcon(ImageVector.vectorResource(R.drawable.ic_github), ChipAccent.Neutral) },
            onClick = { openUrl(context, sourceUrl) },
        )
        GroupedRow(
            title = stringResource(R.string.settings_changelog),
            position = Position.Middle,
            leading = { CategoryIcon(AppIcons.history(), ChipAccent.Neutral) },
            onClick = onOpenChangelog,
        )
        GroupedRow(
            title = stringResource(R.string.settings_license),
            position = Position.Middle,
            leading = { CategoryIcon(AppIcons.gavel(), ChipAccent.Neutral) },
            onClick = onOpenLicense,
        )
        GroupedRow(
            title = stringResource(R.string.settings_privacy),
            position = Position.Bottom,
            leading = { CategoryIcon(AppIcons.privacyTip(), ChipAccent.Neutral) },
            onClick = onOpenPrivacy,
        )

        AppVersionText()
        Spacer(Modifier.height(pillInset + 16.dp))
    }
}

@Composable
private fun AboutCard() {
    AboutCard(
        logo = { AppLogo() },
        appName = stringResource(R.string.app_name),
        author = stringResource(R.string.settings_about_author),
        primaryLinks = emptyList(),
        position = Position.Alone,
    )
}

@Composable
private fun ReportProblemRow(position: Position) {
    val context = LocalContext.current
    var report by remember { mutableStateOf<String?>(null) }

    GroupedRow(
        title = stringResource(R.string.settings_report_problem),
        summary = stringResource(R.string.settings_report_problem_hint),
        position = position,
        leading = { CategoryIcon(AppIcons.bugReport(), ChipAccent.Neutral) },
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
