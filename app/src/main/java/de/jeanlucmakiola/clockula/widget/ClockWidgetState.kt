package de.jeanlucmakiola.clockula.widget

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import de.jeanlucmakiola.clockula.domain.widget.AnalogClockStyle
import de.jeanlucmakiola.clockula.domain.widget.DigitalClockSettings
import de.jeanlucmakiola.clockula.domain.widget.DigitalClockStyle
import de.jeanlucmakiola.clockula.domain.widget.QuickTimerWidgetSettings
import de.jeanlucmakiola.clockula.domain.widget.parseAnalogClockStyle
import de.jeanlucmakiola.clockula.domain.widget.parseDigitalClockStyle
import de.jeanlucmakiola.clockula.domain.widget.parseQuickTimerDuration

/** Per-instance Glance state key holding the digital widget's [DigitalClockStyle] ([name]). */
internal val WIDGET_DIGITAL_STYLE_KEY = stringPreferencesKey("digital_style")

/** Per-instance Glance state key: show the date line below the time. */
internal val WIDGET_SHOW_DATE_KEY = booleanPreferencesKey("show_date")

/** Per-instance Glance state key: show up to three world-clock cities below the face. */
internal val WIDGET_SHOW_WORLD_CLOCKS_KEY = booleanPreferencesKey("show_world_clocks")

/** Per-instance Glance state key holding the analog widget's [AnalogClockStyle] ([name]). */
internal val WIDGET_ANALOG_STYLE_KEY = stringPreferencesKey("analog_style")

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

internal fun quickTimerSettings(durationMillis: Long?): QuickTimerWidgetSettings =
    QuickTimerWidgetSettings(duration = parseQuickTimerDuration(durationMillis))

internal val QuickTimerWidgetSettings.durationMillis: Long
    get() = duration.inWholeMilliseconds
