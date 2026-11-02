package de.jeanlucmakiola.clockula.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.WeekStartPref
import de.jeanlucmakiola.clockula.domain.resolveFirstDay
import de.jeanlucmakiola.floret.components.GroupedHint
import de.jeanlucmakiola.floret.components.OptionPicker
import java.time.format.TextStyle
import java.util.Locale

/** A pinned day is the locale's own weekday name, so no per-day string is needed. */
@Composable
internal fun weekStartText(pref: WeekStartPref): String = when (pref) {
    WeekStartPref.Auto -> stringResource(R.string.settings_week_start_auto)
    is WeekStartPref.Day -> pref.day.getDisplayName(TextStyle.FULL, rememberDefaultLocale())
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
    val locale = rememberDefaultLocale()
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

@Composable
private fun rememberDefaultLocale(): Locale {
    val configuration = LocalConfiguration.current
    return remember(configuration) { Locale.getDefault() }
}
