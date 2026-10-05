package de.jeanlucmakiola.clockula.widget

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import de.jeanlucmakiola.clockula.domain.widget.AnalogClockStyle
import de.jeanlucmakiola.clockula.domain.widget.DigitalClockSettings
import de.jeanlucmakiola.clockula.domain.widget.DigitalClockStyle
import de.jeanlucmakiola.clockula.domain.widget.WidgetColorTheme
import de.jeanlucmakiola.clockula.domain.widget.WidgetColors
import de.jeanlucmakiola.clockula.domain.widget.parseDigitalClockStyle
import de.jeanlucmakiola.clockula.domain.widget.parseWidgetColors

/** Per-instance Glance state key holding the digital widget's [DigitalClockStyle] ([name]). */
internal val WIDGET_DIGITAL_STYLE_KEY = stringPreferencesKey("digital_style")

/** Per-instance Glance state key: show the date line below the time. */
internal val WIDGET_SHOW_DATE_KEY = booleanPreferencesKey("show_date")

/** Per-instance Glance state key: show up to three world-clock cities below the face. */
internal val WIDGET_SHOW_WORLD_CLOCKS_KEY = booleanPreferencesKey("show_world_clocks")

/** Per-instance Glance state key holding the analog widget's [AnalogClockStyle] ([name]). */
internal val WIDGET_ANALOG_STYLE_KEY = stringPreferencesKey("analog_style")

/**
 * Per-instance Glance state key holding the tab a clock widget — digital or
 * analog — opens on tap: a `ClockWidgetTapTarget` ([name]).
 */
internal val WIDGET_TAP_TARGET_KEY = stringPreferencesKey("tap_target")

/** Per-instance Glance state key holding the stopwatch widget's `StopwatchWidgetStyle` ([name]). */
internal val WIDGET_STOPWATCH_STYLE_KEY = stringPreferencesKey("stopwatch_style")

/** Per-instance Glance state key holding the quick-timer widget's configured duration, in millis. */
internal val WIDGET_QUICK_TIMER_DURATION_KEY = longPreferencesKey("quick_timer_duration_millis")

/** Per-instance Glance state key: the id of the timer this quick-timer widget last started (`timer/receiver/QuickTimerReceiver.kt`). */
internal val WIDGET_QUICK_TIMER_ID_KEY = longPreferencesKey("quick_timer_timer_id")

internal fun parseDigitalClockSettings(style: String?, showDate: Boolean?, showWorldClocks: Boolean?): DigitalClockSettings =
    DigitalClockSettings(
        style = parseDigitalClockStyle(style),
        showDate = showDate ?: true,
        showWorldClocks = showWorldClocks ?: false,
    )

/** Per-instance Glance state key holding any widget's [WidgetColorTheme] ([name]); every widget has its colours. */
internal val WIDGET_THEME_KEY = stringPreferencesKey("widget_theme")

/** Per-instance Glance state key: use the wallpaper's colours (Android 12+) rather than the app's own. */
internal val WIDGET_WALLPAPER_COLORS_KEY = booleanPreferencesKey("widget_wallpaper_colors")

/** This instance's [WidgetColors]; an instance that never saved any gets the defaults, i.e. the look from before they existed. */
internal fun Preferences.widgetColors(): WidgetColors = parseWidgetColors(this[WIDGET_THEME_KEY], this[WIDGET_WALLPAPER_COLORS_KEY])

internal fun MutablePreferences.setWidgetColors(colors: WidgetColors) {
    this[WIDGET_THEME_KEY] = colors.theme.name
    this[WIDGET_WALLPAPER_COLORS_KEY] = colors.wallpaperColors
}
