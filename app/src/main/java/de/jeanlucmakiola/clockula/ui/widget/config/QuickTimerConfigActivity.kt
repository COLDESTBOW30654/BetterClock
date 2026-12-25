package de.jeanlucmakiola.clockula.ui.widget.config

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.domain.widget.QuickTimerWidgetSettings
import de.jeanlucmakiola.clockula.domain.widget.WidgetColors
import de.jeanlucmakiola.clockula.domain.widget.parseQuickTimerDuration
import de.jeanlucmakiola.clockula.ui.common.AdaptiveFullScreenPicker
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIcon
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.timers.TimerDurationDialog
import de.jeanlucmakiola.clockula.widget.QuickTimerWidget
import de.jeanlucmakiola.clockula.widget.WIDGET_QUICK_TIMER_DURATION_KEY
import de.jeanlucmakiola.clockula.widget.setWidgetColors
import de.jeanlucmakiola.clockula.widget.widgetColors
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.components.SelectedCheck
import de.jeanlucmakiola.floret.components.positionOf
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.time.Duration

/**
 * The quick-timer widget's configuration: which duration it starts on tap —
 * one of [QuickTimerWidgetSettings.OPTIONS], the Timers screen's own built-in
 * quick-start durations up to the widget's 59:59 cap, or a custom one typed
 * on the timer keypad — and its colours ([WidgetColorsSection]), saved
 * together on OK.
 */
@AndroidEntryPoint
class QuickTimerConfigActivity : WidgetConfigActivity() {

    @Composable
    override fun Content() {
        // `null` until read: see `ClockWidgetConfigActivity`.
        var duration by remember { mutableStateOf<Duration?>(null) }
        var colors by remember { mutableStateOf<WidgetColors?>(null) }
        var showDurationPicker by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(glanceId) {
            val state = getAppWidgetState(this@QuickTimerConfigActivity, PreferencesGlanceStateDefinition, glanceId)
            duration = parseQuickTimerDuration(state[WIDGET_QUICK_TIMER_DURATION_KEY])
            colors = state.widgetColors()
        }
        val currentDuration = duration ?: return
        val currentColors = colors ?: return
        WidgetSettingsScreen(
            title = stringResource(R.string.widget_quick_timer_config_title),
            onSave = {
                save {
                    updateAppWidgetState(this@QuickTimerConfigActivity, glanceId) { prefs ->
                        prefs[WIDGET_QUICK_TIMER_DURATION_KEY] = currentDuration.inWholeMilliseconds
                        prefs.setWidgetColors(currentColors)
                    }
                    QuickTimerWidget().update(this@QuickTimerConfigActivity, glanceId)
                }
            },
            onDismiss = ::dismiss,
        ) {
            AdaptiveGroupCard {
                AdaptiveRow(
                    title = stringResource(R.string.timer_editor_duration),
                    summary = ClockFormat.countdown(currentDuration),
                    position = Position.Alone,
                    showArrow = true,
                    onClick = { showDurationPicker = true },
                )
            }
            WidgetColorsSection(colors = currentColors, onColorsChange = { colors = it })
        }

        if (showDurationPicker) {
            QuickTimerPicker(
                selected = currentDuration,
                onSelect = { duration = it },
                onDismiss = { showDurationPicker = false },
            )
        }
    }
}

/**
 * The listed durations, then "Custom…", which opens the timer keypad. A
 * stored duration that isn't listed marks the Custom row instead, with the
 * value as its summary, so the picker always shows what the widget starts.
 * Picking either closes it. Also the quick-timer Quick Settings tile's whole
 * settings screen (`ui/tile/TilePreferencesActivity.kt`), which shares the
 * widget's durations.
 */
@Composable
internal fun QuickTimerPicker(
    selected: Duration,
    onSelect: (Duration) -> Unit,
    onDismiss: () -> Unit,
    title: String = stringResource(R.string.timer_editor_duration),
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    var typing by rememberSaveable { mutableStateOf(false) }
    val options = QuickTimerWidgetSettings.OPTIONS
    val count = options.size + 1

    AdaptiveFullScreenPicker(title = title, onDismiss = onDismiss) {
        AdaptiveGroupCard {
            options.forEachIndexed { index, option ->
                val isSelected = option == selected
                AdaptiveRow(
                    title = ClockFormat.countdown(option),
                    position = positionOf(index, count),
                    trailing = if (isSelected) {
                        {
                            if (isMiuix) {
                                AdaptiveIcon(
                                    imageVector = AppIcons.check(),
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.primary,
                                )
                            } else {
                                SelectedCheck()
                            }
                        }
                    } else {
                        null
                    },
                    onClick = {
                        onSelect(option)
                        onDismiss()
                    },
                )
            }
            val custom = QuickTimerWidgetSettings.isCustom(selected)
            AdaptiveRow(
                title = stringResource(R.string.widget_quick_timer_custom),
                summary = if (custom) ClockFormat.countdown(selected) else null,
                position = positionOf(options.size, count),
                trailing = if (custom) {
                    {
                        if (isMiuix) {
                            AdaptiveIcon(
                                imageVector = AppIcons.check(),
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                            )
                        } else {
                            SelectedCheck()
                        }
                    }
                } else {
                    null
                },
                onClick = { typing = true },
            )
        }
    }

    if (typing) {
        TimerDurationDialog(
            title = stringResource(R.string.widget_quick_timer_custom_title),
            accepts = QuickTimerWidgetSettings::accepts,
            rangeHint = stringResource(R.string.widget_quick_timer_range_hint),
            onConfirm = {
                typing = false
                onSelect(it)
                onDismiss()
            },
            onDismiss = { typing = false },
        )
    }
}
