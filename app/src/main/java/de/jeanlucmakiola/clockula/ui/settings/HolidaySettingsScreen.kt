package de.jeanlucmakiola.clockula.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.holiday.HolidayKind
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.alarms.holidayKindLabel
import de.jeanlucmakiola.clockula.ui.alarms.holidaySourceLabel
import de.jeanlucmakiola.clockula.ui.alarms.holidaySyncErrorLabel
import de.jeanlucmakiola.clockula.ui.common.AdaptiveButton
import de.jeanlucmakiola.clockula.ui.common.AdaptiveCheckboxRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveChoiceRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveDialog
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveHint
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIcon
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIconButton
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSectionHeader
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSubScaffold
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSwitchRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextButton
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextField
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.shell.LocalLivePillInset
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.components.positionOf
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun HolidaySettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HolidaySettingsViewModel = hiltViewModel(),
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val state by viewModel.state.collectAsStateWithLifecycle()
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { viewModel.onCalendarPermissionChanged() }

    var showAddOverride by remember { mutableStateOf(false) }

    val primaryTextColor = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface
    val secondaryTextColor = if (isMiuix) {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val bodyStyle = if (isMiuix) MiuixTheme.textStyles.body2 else MaterialTheme.typography.bodyMedium
    val smallStyle = if (isMiuix) MiuixTheme.textStyles.footnote1 else MaterialTheme.typography.bodySmall
    val onPrimaryColor = if (isMiuix) MiuixTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimary

    AdaptiveSubScaffold(
        title = stringResource(R.string.settings_holidays_title),
        onBack = onBack,
        modifier = modifier,
        predictiveBack = true,
    ) {
        val loaded = state ?: return@AdaptiveSubScaffold
        var urlDraft by remember(loaded.syncUrl) { mutableStateOf(loaded.syncUrl) }
        var offKwDraft by remember(loaded.offKeywords) { mutableStateOf(loaded.offKeywords) }
        var workKwDraft by remember(loaded.workKeywords) { mutableStateOf(loaded.workKeywords) }

        LaunchedEffect(loaded.calendarPermissionGranted) {
            if (loaded.calendarPermissionGranted && loaded.availableCalendars.isEmpty()) {
                viewModel.onCalendarPermissionChanged()
            }
        }

        loaded.banner?.let { banner ->
            val text = when (banner) {
                is HolidayBannerState.Synced -> stringResource(
                    R.string.holiday_sync_success,
                    banner.count,
                    banner.years.sorted().joinToString(", "),
                )
                is HolidayBannerState.Failed -> holidaySyncErrorLabel(banner.error)
            }
            val bannerColor = when {
                banner is HolidayBannerState.Failed && isMiuix -> MiuixTheme.colorScheme.error
                banner is HolidayBannerState.Failed -> MaterialTheme.colorScheme.error
                isMiuix -> MiuixTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.primary
            }
            AdaptiveGroupCard(insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    AdaptiveText(
                        text = text,
                        style = bodyStyle,
                        color = bannerColor,
                        modifier = Modifier.weight(1f),
                    )
                    AdaptiveTextButton(
                        text = stringResource(android.R.string.ok),
                        primary = true,
                        onClick = viewModel::onDismissBanner,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        AdaptiveSectionHeader(stringResource(R.string.holiday_section_status))
        AdaptiveGroupCard(insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
            AdaptiveText(
                text = stringResource(R.string.holiday_priority_hint),
                style = smallStyle,
                color = secondaryTextColor,
            )
            Spacer(Modifier.height(8.dp))
            AdaptiveText(
                text = stringResource(
                    R.string.holiday_built_in_years,
                    loaded.builtInYears.sorted().joinToString(", ").ifEmpty { "-" },
                ),
                style = bodyStyle,
                color = primaryTextColor,
            )
            loaded.summaries.forEach { summary ->
                val label = holidaySourceLabel(summary.source) + (summary.year?.let { " ($it)" } ?: "")
                AdaptiveText(
                    text = "$label · ${stringResource(R.string.holiday_summary_count, summary.count)}",
                    style = smallStyle,
                    color = secondaryTextColor,
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        AdaptiveSectionHeader(stringResource(R.string.holiday_section_online))
        AdaptiveGroupCard {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                AdaptiveTextField(
                    value = urlDraft,
                    onValueChange = { urlDraft = it },
                    label = stringResource(R.string.holiday_sync_url_label),
                    modifier = Modifier.fillMaxWidth(),
                )
                AdaptiveText(
                    text = stringResource(R.string.holiday_sync_url_hint),
                    style = smallStyle,
                    color = secondaryTextColor,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            AdaptiveSwitchRow(
                title = stringResource(R.string.holiday_sync_auto),
                checked = loaded.autoSync,
                onCheckedChange = viewModel::onAutoSyncChanged,
                position = Position.Middle,
            )
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                val lastSyncText = if (loaded.lastSyncMillis > 0L) {
                    val formatted = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                        .format(Instant.ofEpochMilli(loaded.lastSyncMillis).atZone(loaded.zone))
                    stringResource(R.string.holiday_last_sync, formatted)
                } else {
                    stringResource(R.string.holiday_last_sync_never)
                }
                AdaptiveText(text = lastSyncText, style = smallStyle, color = secondaryTextColor)
                Spacer(Modifier.height(10.dp))
                AdaptiveButton(
                    primary = true,
                    onClick = {
                        viewModel.onSaveSyncUrl(urlDraft)
                        viewModel.onSyncOnline()
                    },
                    enabled = !loaded.syncingOnline,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AdaptiveIcon(AppIcons.sync(), contentDescription = null, tint = onPrimaryColor)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    AdaptiveText(
                        text = stringResource(
                            if (loaded.syncingOnline) R.string.holiday_syncing else R.string.holiday_sync_now,
                        ),
                        color = onPrimaryColor,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        AdaptiveSectionHeader(stringResource(R.string.holiday_section_calendar))
        AdaptiveGroupCard {
            if (!loaded.calendarPermissionGranted) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    AdaptiveText(
                        text = stringResource(R.string.holiday_calendar_permission_title),
                        style = if (isMiuix) MiuixTheme.textStyles.headline1 else MaterialTheme.typography.titleSmall,
                        color = primaryTextColor,
                    )
                    Spacer(Modifier.height(4.dp))
                    AdaptiveText(
                        text = stringResource(R.string.holiday_calendar_permission_desc),
                        style = smallStyle,
                        color = secondaryTextColor,
                    )
                    Spacer(Modifier.height(10.dp))
                    AdaptiveButton(
                        primary = true,
                        onClick = { permissionLauncher.launch(Manifest.permission.READ_CALENDAR) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        AdaptiveText(
                            text = stringResource(R.string.holiday_calendar_grant),
                            color = onPrimaryColor,
                        )
                    }
                }
            } else {
                if (loaded.availableCalendars.isEmpty()) {
                    AdaptiveText(
                        text = stringResource(R.string.holiday_calendar_none),
                        style = bodyStyle,
                        color = secondaryTextColor,
                        modifier = Modifier.padding(16.dp),
                    )
                } else {
                    loaded.availableCalendars.forEachIndexed { idx, cal ->
                        AdaptiveCheckboxRow(
                            title = cal.displayName,
                            summary = cal.accountName.ifBlank { null },
                            checked = cal.id in loaded.selectedCalendarIds,
                            onCheckedChange = { viewModel.onToggleCalendarId(cal.id) },
                            position = positionOf(idx, loaded.availableCalendars.size),
                        )
                    }
                }
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    AdaptiveTextField(
                        value = offKwDraft,
                        onValueChange = { offKwDraft = it },
                        label = stringResource(R.string.holiday_keywords_off),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    AdaptiveTextField(
                        value = workKwDraft,
                        onValueChange = { workKwDraft = it },
                        label = stringResource(R.string.holiday_keywords_work),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    AdaptiveButton(
                        primary = true,
                        onClick = {
                            viewModel.onSaveKeywords(offKwDraft, workKwDraft)
                            viewModel.onSyncSystemCalendars()
                        },
                        enabled = !loaded.syncingCalendars,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        AdaptiveText(
                            text = stringResource(
                                if (loaded.syncingCalendars) R.string.holiday_syncing else R.string.holiday_calendar_sync_now,
                            ),
                            color = onPrimaryColor,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        AdaptiveSectionHeader(stringResource(R.string.holiday_section_manual))
        AdaptiveGroupCard {
            AdaptiveRow(
                title = stringResource(R.string.holiday_manual_add),
                leading = {
                    Box(Modifier.padding(end = 12.dp)) {
                        AdaptiveIcon(AppIcons.add(), contentDescription = null)
                    }
                },
                position = if (loaded.manualOverrides.isEmpty()) Position.Alone else Position.Top,
                showArrow = true,
                onClick = { showAddOverride = true },
            )
            loaded.manualOverrides.forEachIndexed { index, record ->
                AdaptiveRow(
                    title = "${record.date} · ${holidayKindLabel(record.kind)}",
                    summary = record.name.ifBlank { null },
                    position = positionOf(index + 1, loaded.manualOverrides.size + 1),
                    trailing = {
                        AdaptiveIconButton(onClick = { viewModel.onDeleteManualOverride(record.date) }) {
                            AdaptiveIcon(
                                AppIcons.delete(),
                                contentDescription = stringResource(R.string.holiday_manual_delete),
                            )
                        }
                    },
                )
            }
        }
        if (loaded.manualOverrides.isEmpty()) {
            Spacer(Modifier.height(6.dp))
            AdaptiveHint(stringResource(R.string.holiday_manual_empty))
        }

        Spacer(Modifier.height(LocalLivePillInset.current + 16.dp))

        if (showAddOverride) {
            AddManualOverrideDialog(
                defaultDate = loaded.today,
                onConfirm = { date, kind, note ->
                    viewModel.onSetManualOverride(date, kind, note)
                    showAddOverride = false
                },
                onDismiss = { showAddOverride = false },
            )
        }
    }
}

@Composable
private fun AddManualOverrideDialog(
    defaultDate: LocalDate,
    onConfirm: (LocalDate, HolidayKind, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var dateText by remember { mutableStateOf(defaultDate.toString()) }
    var kind by remember { mutableStateOf(HolidayKind.OFF_DAY) }
    var note by remember { mutableStateOf("") }
    val parsed = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()

    AdaptiveDialog(
        show = true,
        title = stringResource(R.string.holiday_manual_add),
        onDismissRequest = onDismiss,
        confirmButton = {
            AdaptiveTextButton(
                text = stringResource(android.R.string.ok),
                primary = true,
                enabled = parsed != null,
                onClick = { parsed?.let { onConfirm(it, kind, note) } },
            )
        },
        dismissButton = {
            AdaptiveTextButton(
                text = stringResource(android.R.string.cancel),
                onClick = onDismiss,
            )
        },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AdaptiveTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = "YYYY-MM-DD",
                    isError = parsed == null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                AdaptiveChoiceRow(
                    options = listOf(HolidayKind.OFF_DAY, HolidayKind.WORK_DAY),
                    selected = kind,
                    label = {
                        stringResource(
                            if (it == HolidayKind.OFF_DAY) R.string.holiday_kind_off else R.string.holiday_kind_work,
                        )
                    },
                    onSelect = { kind = it },
                )
                AdaptiveTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = stringResource(R.string.holiday_manual_note_label),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    )
}
