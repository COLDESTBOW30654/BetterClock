package de.jeanlucmakiola.clockula.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import de.jeanlucmakiola.clockula.domain.WeekStartPref
import de.jeanlucmakiola.clockula.domain.resolveFirstDay
import java.time.DayOfWeek
import java.util.Locale

/**
 * The stored "Week starts on" choice (#30), provided once by `MainActivity` for
 * every screen that lays out a week. Auto outside it, as in a preview.
 */
internal val LocalWeekStart: ProvidableCompositionLocal<WeekStartPref> =
    compositionLocalOf { WeekStartPref.Auto }

/** The chosen first day of week, or the locale's own, re-read with the configuration. */
@Composable
internal fun rememberWeekStart(): DayOfWeek {
    val locale = rememberLocale()
    val weekStart = LocalWeekStart.current
    return remember(locale, weekStart) { weekStart.resolveFirstDay(locale) }
}

/**
 * The locale day names and the week's first day are read in. Keyed on the
 * configuration, so a language change re-reads both; shared, so the repeat-day
 * buttons, the alarm summaries and the week-start picker never disagree.
 */
@Composable
internal fun rememberLocale(): Locale {
    val configuration = LocalConfiguration.current
    return remember(configuration) { Locale.getDefault() }
}
