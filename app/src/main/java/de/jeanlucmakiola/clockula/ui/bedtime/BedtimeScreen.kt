package de.jeanlucmakiola.clockula.ui.bedtime

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import de.jeanlucmakiola.clockula.ui.alarms.AlarmTimePickerDialog
import de.jeanlucmakiola.clockula.ui.alarms.RepeatDaySelector
import de.jeanlucmakiola.clockula.ui.common.rememberAlarmTimeFormatter
import de.jeanlucmakiola.clockula.ui.settings.SettingsHint
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.GroupedSectionHeader
import de.jeanlucmakiola.floret.components.OptionPicker
import de.jeanlucmakiola.floret.components.Position

/** Which of the screen's dialogs is open. */
private enum class BedtimePicker { BEDTIME, WAKE_TIME, REMINDER }

/**
 * Bedtime (issue #1): an opt-in Do Not Disturb mode that Clockula turns on at
 * bedtime and off at the wake-up time, with an optional reminder before it
 * starts and, on Android 15 and later, screen effects. Reached from Settings
 * rather than a fifth tab, from the reminder, and from the mode's own page in
 * the system settings.
 */
@Composable
fun BedtimeScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BedtimeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val formatTime = rememberAlarmTimeFormatter()
    var picker by rememberSaveable { mutableStateOf<BedtimePicker?>(null) }

    // Access is granted in the system's settings, so it is re-read whenever
    // the user comes back from there.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val loaded = state as? BedtimeUiState.Loaded

    CollapsingScaffold(
        title = stringResource(R.string.bedtime_title),
        onBack = onBack,
        modifier = modifier,
    ) {
        if (loaded == null) return@CollapsingScaffold
        val settings = loaded.settings

        SettingsHint(stringResource(R.string.bedtime_hint))
        Spacer(Modifier.height(8.dp))

        GroupedRow(
            title = stringResource(R.string.bedtime_enabled),
            summary = when {
                !settings.enabled -> stringResource(R.string.bedtime_enabled_off)
                // No window at all (BedtimeSchedule): say so rather than "On".
                settings.bedtime == settings.wakeTime -> stringResource(R.string.bedtime_enabled_same_time)
                else -> stringResource(
                    R.string.bedtime_enabled_on,
                    formatTime(settings.bedtime),
                    formatTime(settings.wakeTime),
                )
            },
            position = Position.Alone,
            trailing = {
                Switch(checked = settings.enabled, onCheckedChange = viewModel::onEnabledChanged)
            },
            onClick = { viewModel.onEnabledChanged(!settings.enabled) },
        )

        // The onboarding step: access is a special app access the user grants
        // by hand, so the row says what it is for and opens the right page.
        if (!loaded.hasAccess) {
            Spacer(Modifier.height(16.dp))
            GroupedRow(
                title = stringResource(R.string.bedtime_access_title),
                summary = stringResource(R.string.bedtime_access_summary),
                position = Position.Alone,
                leading = {
                    Icon(
                        Icons.Rounded.DoNotDisturbOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                    )
                },
                trailing = {
                    TextButton(onClick = { openAccessSettings(context) }) {
                        Text(stringResource(R.string.bedtime_access_allow))
                    }
                },
                onClick = { openAccessSettings(context) },
            )
        }

        GroupedSectionHeader(stringResource(R.string.bedtime_section_schedule))
        GroupedRow(
            title = stringResource(R.string.bedtime_start),
            summary = formatTime(settings.bedtime),
            position = Position.Top,
            onClick = { picker = BedtimePicker.BEDTIME },
        )
        GroupedRow(
            title = stringResource(R.string.bedtime_wake),
            summary = formatTime(settings.wakeTime),
            position = Position.Middle,
            onClick = { picker = BedtimePicker.WAKE_TIME },
        )
        RepeatDaySelector(
            repeatDays = settings.days,
            onDayToggled = viewModel::onDayToggled,
            position = Position.Bottom,
        )
        SettingsHint(stringResource(R.string.bedtime_days_hint))

        GroupedSectionHeader(stringResource(R.string.bedtime_section_reminder))
        GroupedRow(
            title = stringResource(R.string.bedtime_reminder),
            summary = reminderText(settings.reminderMinutes),
            position = Position.Alone,
            onClick = { picker = BedtimePicker.REMINDER },
        )

        GroupedSectionHeader(stringResource(R.string.bedtime_section_effects))
        if (loaded.supportsEffects) {
            EffectRow(
                title = stringResource(R.string.bedtime_effect_grayscale),
                checked = settings.effects.grayscale,
                position = Position.Top,
                onChange = viewModel::onGrayscaleChanged,
            )
            EffectRow(
                title = stringResource(R.string.bedtime_effect_dim_wallpaper),
                checked = settings.effects.dimWallpaper,
                position = Position.Middle,
                onChange = viewModel::onDimWallpaperChanged,
            )
            EffectRow(
                title = stringResource(R.string.bedtime_effect_dark_theme),
                checked = settings.effects.darkTheme,
                position = Position.Middle,
                onChange = viewModel::onDarkThemeChanged,
            )
            EffectRow(
                title = stringResource(R.string.bedtime_effect_hide_aod),
                checked = settings.effects.hideAlwaysOnDisplay,
                position = Position.Bottom,
                onChange = viewModel::onHideAlwaysOnDisplayChanged,
            )
            val ruleId = loaded.ruleId
            if (ruleId != null) {
                Spacer(Modifier.height(16.dp))
                GroupedRow(
                    title = stringResource(R.string.bedtime_open_mode),
                    summary = stringResource(R.string.bedtime_open_mode_summary),
                    position = Position.Alone,
                    onClick = { openModeSettings(context, ruleId) },
                )
            }
        } else {
            SettingsHint(stringResource(R.string.bedtime_effects_unavailable))
        }

        Spacer(Modifier.height(16.dp))
        SettingsHint(stringResource(R.string.bedtime_alarms_note))
        Spacer(Modifier.height(8.dp))
        SettingsHint(stringResource(R.string.bedtime_wellbeing_note))
        Spacer(Modifier.height(16.dp))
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
        BedtimePicker.REMINDER -> OptionPicker(
            title = stringResource(R.string.bedtime_reminder),
            // A restored value the picker does not offer stays choosable.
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
private fun EffectRow(title: String, checked: Boolean, position: Position, onChange: (Boolean) -> Unit) {
    GroupedRow(
        title = title,
        position = position,
        trailing = { Switch(checked = checked, onCheckedChange = onChange) },
        onClick = { onChange(!checked) },
    )
}

@Composable
private fun reminderText(minutes: Int): String = if (minutes <= 0) {
    stringResource(R.string.bedtime_reminder_off)
} else {
    pluralStringResource(R.plurals.bedtime_reminder_before, minutes, minutes)
}

/** Guarded like the self-check's fixes: a settings page a device cannot open must not crash the row. */
private fun openAccessSettings(context: Context) {
    runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
}

/** Android 15's page for one mode; the link is only offered there. */
private fun openModeSettings(context: Context, ruleId: String) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_AUTOMATIC_ZEN_RULE_SETTINGS).putExtra(Settings.EXTRA_AUTOMATIC_ZEN_RULE_ID, ruleId),
        )
    }
}
