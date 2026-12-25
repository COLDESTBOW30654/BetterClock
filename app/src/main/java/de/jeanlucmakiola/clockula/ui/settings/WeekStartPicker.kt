package de.jeanlucmakiola.clockula.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.WeekStartPref
import de.jeanlucmakiola.clockula.domain.resolveFirstDay
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.AdaptiveOptionPicker
import de.jeanlucmakiola.clockula.ui.common.rememberLocale
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.components.GroupedHint
import de.jeanlucmakiola.floret.components.OptionPicker
import java.time.format.TextStyle

/** A pinned day is the locale's own weekday name, so no per-day string is needed. */
@Composable
internal fun weekStartText(pref: WeekStartPref): String = when (pref) {
    WeekStartPref.Auto -> stringResource(R.string.settings_week_start_auto)
    is WeekStartPref.Day -> pref.day.getDisplayName(TextStyle.FULL, rememberLocale())
}

/** The row's summary: a pinned day, or "Automatic (Monday)" with the day it resolves to. */
@Composable
internal fun weekStartSummary(pref: WeekStartPref): String = when (pref) {
    WeekStartPref.Auto -> stringResource(
        R.string.settings_week_start_auto_row,
        weekStartText(WeekStartPref.Day(pref.resolveFirstDay(rememberLocale()))),
    )
    is WeekStartPref.Day -> weekStartText(pref)
}

/**
 * The week-start chooser (#30), after Calendula's but without its month-grid
 * preview: Clockula has no grid to rearrange. "Automatic" carries the day it
 * resolves to as its summary, read from the same locale the repeat-day
 * buttons resolve it from, so the two never disagree.
 */
@Composable
internal fun WeekStartPicker(
    selected: WeekStartPref,
    onSelect: (WeekStartPref) -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = rememberLocale()
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        AdaptiveOptionPicker(
            title = stringResource(R.string.settings_week_start),
            options = WeekStartPref.OPTIONS,
            selected = selected,
            label = { weekStartText(it) },
            summary = { option ->
                if (option == WeekStartPref.Auto) {
                    stringResource(
                        R.string.settings_week_start_auto_summary,
                        weekStartText(WeekStartPref.Day(option.resolveFirstDay(locale))),
                    )
                } else {
                    null
                }
            },
            onSelect = onSelect,
            onDismiss = onDismiss,
        )
        return
    }
    OptionPicker(
        title = stringResource(R.string.settings_week_start),
        header = { GroupedHint(stringResource(R.string.settings_week_start_hint), verticalPadding = 8.dp) },
        options = WeekStartPref.OPTIONS,
        selected = selected,
        label = { weekStartText(it) },
        summary = { option ->
            if (option == WeekStartPref.Auto) {
                stringResource(
                    R.string.settings_week_start_auto_summary,
                    weekStartText(WeekStartPref.Day(option.resolveFirstDay(locale))),
                )
            } else {
                null
            }
        },
        onSelect = onSelect,
        onDismiss = onDismiss,
    )
}
