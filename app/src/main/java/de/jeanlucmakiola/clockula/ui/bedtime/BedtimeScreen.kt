package de.jeanlucmakiola.clockula.ui.bedtime

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeLimits
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.alarms.AlarmTimePickerDialog
import de.jeanlucmakiola.clockula.ui.alarms.RepeatDaySelector
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveHint
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIcon
import de.jeanlucmakiola.clockula.ui.common.AdaptiveOptionPicker
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSectionHeader
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSubScaffold
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSwitchRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextButton
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.common.rememberAlarmTimeFormatter
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.components.Position
import top.yukonga.miuix.kmp.theme.MiuixTheme

private enum class BedtimePicker { BEDTIME, WAKE_TIME, REMINDER }

@Composable
fun BedtimeScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BedtimeViewModel = hiltViewModel(),
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val formatTime = rememberAlarmTimeFormatter()
    var picker by rememberSaveable { mutableStateOf<BedtimePicker?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val loaded = state as? BedtimeUiState.Loaded

    AdaptiveSubScaffold(
        title = stringResource(R.string.bedtime_title),
        onBack = onBack,
        modifier = modifier,
    ) {
        if (loaded == null) return@AdaptiveSubScaffold
        val settings = loaded.settings

        AdaptiveHint(stringResource(R.string.bedtime_hint))
        Spacer(Modifier.height(8.dp))

        AdaptiveGroupCard {
            AdaptiveSwitchRow(
                title = stringResource(R.string.bedtime_enabled),
                summary = when {
                    !settings.enabled -> stringResource(R.string.bedtime_enabled_off)
                    settings.bedtime == settings.wakeTime -> stringResource(R.string.bedtime_enabled_same_time)
                    else -> stringResource(
                        R.string.bedtime_enabled_on,
                        formatTime(settings.bedtime),
                        formatTime(settings.wakeTime),
                    )
                },
                checked = settings.enabled,
                onCheckedChange = viewModel::onEnabledChanged,
                position = Position.Alone,
            )
        }

        if (!loaded.hasAccess) {
            Spacer(Modifier.height(16.dp))
            AdaptiveGroupCard {
                AdaptiveRow(
                    title = stringResource(R.string.bedtime_access_title),
                    summary = stringResource(R.string.bedtime_access_summary),
                    position = Position.Alone,
                    leading = {
                        Box(Modifier.padding(end = 12.dp)) {
                            AdaptiveIcon(
                                AppIcons.doNotDisturb(),
                                contentDescription = null,
                                tint = if (isMiuix) {
                                    MiuixTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.tertiary
                                },
                            )
                        }
                    },
                    trailing = {
                        AdaptiveTextButton(
                            text = stringResource(R.string.bedtime_access_allow),
                            primary = true,
                            onClick = { openAccessSettings(context) },
                        )
                    },
                    onClick = { openAccessSettings(context) },
                )
            }
        }

        AdaptiveSectionHeader(stringResource(R.string.bedtime_section_schedule))
        AdaptiveGroupCard {
            AdaptiveRow(
                title = stringResource(R.string.bedtime_start),
                summary = formatTime(settings.bedtime),
                position = Position.Top,
                showArrow = true,
                onClick = { picker = BedtimePicker.BEDTIME },
            )
            AdaptiveRow(
                title = stringResource(R.string.bedtime_wake),
                summary = formatTime(settings.wakeTime),
                position = Position.Middle,
                showArrow = true,
                onClick = { picker = BedtimePicker.WAKE_TIME },
            )
            RepeatDaySelector(
                repeatDays = settings.days,
                onDayToggled = viewModel::onDayToggled,
                position = Position.Bottom,
            )
        }
        AdaptiveHint(stringResource(R.string.bedtime_days_hint))

        AdaptiveSectionHeader(stringResource(R.string.bedtime_section_reminder))
        AdaptiveGroupCard {
            AdaptiveRow(
                title = stringResource(R.string.bedtime_reminder),
                summary = reminderText(settings.reminderMinutes),
                position = Position.Alone,
                showArrow = true,
                onClick = { picker = BedtimePicker.REMINDER },
            )
        }

        AdaptiveSectionHeader(stringResource(R.string.bedtime_section_effects))
        if (loaded.supportsEffects) {
            AdaptiveGroupCard {
                AdaptiveSwitchRow(
                    title = stringResource(R.string.bedtime_effect_grayscale),
                    checked = settings.effects.grayscale,
                    onCheckedChange = viewModel::onGrayscaleChanged,
                    position = Position.Top,
                )
                AdaptiveSwitchRow(
                    title = stringResource(R.string.bedtime_effect_dim_wallpaper),
                    checked = settings.effects.dimWallpaper,
                    onCheckedChange = viewModel::onDimWallpaperChanged,
                    position = Position.Middle,
                )
                AdaptiveSwitchRow(
                    title = stringResource(R.string.bedtime_effect_dark_theme),
                    checked = settings.effects.darkTheme,
                    onCheckedChange = viewModel::onDarkThemeChanged,
                    position = Position.Middle,
                )
                AdaptiveSwitchRow(
                    title = stringResource(R.string.bedtime_effect_hide_aod),
                    checked = settings.effects.hideAlwaysOnDisplay,
                    onCheckedChange = viewModel::onHideAlwaysOnDisplayChanged,
                    position = Position.Bottom,
                )
            }
            val ruleId = loaded.ruleId
            if (ruleId != null) {
                Spacer(Modifier.height(16.dp))
                AdaptiveGroupCard {
                    AdaptiveRow(
                        title = stringResource(R.string.bedtime_open_mode),
                        summary = stringResource(R.string.bedtime_open_mode_summary),
                        position = Position.Alone,
                        showArrow = true,
                        onClick = { openModeSettings(context, ruleId) },
                    )
                }
            }
        } else {
            AdaptiveHint(stringResource(R.string.bedtime_effects_unavailable))
        }

        Spacer(Modifier.height(12.dp))
        AdaptiveHint(stringResource(R.string.bedtime_alarms_note))
        Spacer(Modifier.height(4.dp))
        AdaptiveHint(stringResource(R.string.bedtime_wellbeing_note))
    }

    val settings = loaded?.settings ?: return
    when (picker) {
        null -> Unit
        BedtimePicker.BEDTIME -> AlarmTimePickerDialog(
            initial = settings.bedtime,
            onConfirm = { hour, minute ->
                viewModel.onBedtimeChanged(hour, minute)
                picker = null
            },
            onDismiss = { picker = null },
        )
        BedtimePicker.WAKE_TIME -> AlarmTimePickerDialog(
            initial = settings.wakeTime,
            onConfirm = { hour, minute ->
                viewModel.onWakeTimeChanged(hour, minute)
                picker = null
            },
            onDismiss = { picker = null },
        )
        BedtimePicker.REMINDER -> AdaptiveOptionPicker(
            title = stringResource(R.string.bedtime_reminder),
            options = (BedtimeLimits.REMINDER_CHOICES + settings.reminderMinutes).distinct().sorted(),
            selected = settings.reminderMinutes,
            label = { reminderText(it) },
            onSelect = {
                viewModel.onReminderChanged(it)
                picker = null
            },
            onDismiss = { picker = null },
        )
    }
}

@Composable
private fun reminderText(minutes: Int): String = if (minutes <= 0) {
    stringResource(R.string.bedtime_reminder_off)
} else {
    pluralStringResource(R.plurals.bedtime_reminder_before, minutes, minutes)
}

private fun openAccessSettings(context: Context) {
    runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
}

private fun openModeSettings(context: Context, ruleId: String) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_AUTOMATIC_ZEN_RULE_SETTINGS).putExtra(Settings.EXTRA_AUTOMATIC_ZEN_RULE_ID, ruleId),
        )
    }
}
