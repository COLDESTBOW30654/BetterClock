package de.jeanlucmakiola.clockula.ui.widget

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.os.Build
import android.widget.RemoteViews
import androidx.annotation.ColorInt
import androidx.annotation.ColorRes
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.datastore.preferences.core.Preferences
import androidx.glance.currentState
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.widget.WidgetColors
import de.jeanlucmakiola.clockula.domain.widget.WidgetPaletteMode
import de.jeanlucmakiola.clockula.domain.widget.paletteMode
import de.jeanlucmakiola.clockula.widget.widgetColors

/*
 * A widget instance's own colours ([WidgetColors]) for the parts Glance's
 * theme can't reach: the plain-`RemoteViews` faces, readouts and
 * chronometers, whose colours are the `widget_*` palette resources. By
 * default the launcher resolves those itself, against its day/night and
 * wallpaper; anything else is resolved here, from the same resources under a
 * forced day or night configuration, and handed to the views as concrete
 * colours (or, on API 31+, a day/night pair the launcher picks between).
 */

/** The current widget instance's [WidgetColors]; the defaults outside a widget session. */
internal val LocalWidgetColors = staticCompositionLocalOf { WidgetColors() }

/** Provides this widget instance's stored [WidgetColors] as [LocalWidgetColors]. Inside `provideContent` only. */
@Composable
internal fun ProvideWidgetColors(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalWidgetColors provides currentState<Preferences>().widgetColors(), content = content)
}

/**
 * One `widget_*` palette role: [launcher] is the resource the widgets
 * reference (the wallpaper's tones on API 31+), [app] its app-palette tone,
 * which stays reachable on every API level (`res/values/colors.xml`).
 */
internal enum class WidgetRole(@ColorRes val launcher: Int, @ColorRes val app: Int) {
    SURFACE(R.color.widget_surface, R.color.widget_app_surface),
    ON_SURFACE(R.color.widget_on_surface, R.color.widget_app_on_surface),
    ON_SURFACE_VARIANT(R.color.widget_on_surface_variant, R.color.widget_app_on_surface_variant),
    PRIMARY(R.color.widget_primary, R.color.widget_app_primary),
    PRIMARY_CONTAINER(R.color.widget_primary_container, R.color.widget_app_primary_container),
    ON_PRIMARY_CONTAINER(R.color.widget_on_primary_container, R.color.widget_app_on_primary_container),
    TERTIARY(R.color.widget_tertiary, R.color.widget_app_tertiary),
    TERTIARY_CONTAINER(R.color.widget_tertiary_container, R.color.widget_app_tertiary_container),
    ON_TERTIARY_CONTAINER(R.color.widget_on_tertiary_container, R.color.widget_app_on_tertiary_container),
    ANALOG_DIAL_FILL(R.color.widget_analog_dial_fill, R.color.widget_app_analog_dial_fill),
    ANALOG_DIAL_PRIMARY(R.color.widget_analog_dial_primary, R.color.widget_app_analog_dial_primary),
    ANALOG_DIAL_TERTIARY(R.color.widget_analog_dial_tertiary, R.color.widget_app_analog_dial_tertiary),
    ANALOG_HAND_HOUR(R.color.widget_analog_hand_hour, R.color.widget_app_analog_hand_hour),
    ANALOG_HAND_MINUTE(R.color.widget_analog_hand_minute, R.color.widget_app_analog_hand_minute),
    ANALOG_NUMERAL(R.color.widget_analog_numeral, R.color.widget_app_analog_numeral),
    ANALOG_SECOND(R.color.widget_analog_second, R.color.widget_app_analog_second),
    ANALOG_DATE(R.color.widget_analog_date, R.color.widget_app_analog_date),
    ANALOG_BADGE_PILL(R.color.widget_analog_badge_pill, R.color.widget_app_analog_badge_pill),
    ANALOG_BADGE_PILL_TEXT(R.color.widget_analog_badge_pill_text, R.color.widget_app_analog_badge_pill_text),
}

/** One role's colour as it reaches a view: a resource the launcher resolves, one fixed colour, or a day/night pair. */
internal sealed interface WidgetColor {
    data class Launcher(@ColorRes val res: Int) : WidgetColor
    data class Fixed(@ColorInt val color: Int) : WidgetColor
    data class DayNight(@ColorInt val day: Int, @ColorInt val night: Int) : WidgetColor
}

/** [colors] resolved for this device, one [WidgetRole] at a time. */
internal class WidgetPalette(private val context: Context, colors: WidgetColors) {

    val mode: WidgetPaletteMode = colors.paletteMode(dynamicAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)

    /** True for the default look, where the layouts' own resource colours are already right. */
    val followsLauncher: Boolean get() = mode == WidgetPaletteMode.Launcher

    private val day by lazy { tone(dark = false) }
    private val night by lazy { tone(dark = true) }

    fun color(role: WidgetRole): WidgetColor = when (val mode = mode) {
        WidgetPaletteMode.Launcher -> WidgetColor.Launcher(role.launcher)
        WidgetPaletteMode.AppDayNight -> WidgetColor.DayNight(day.getColor(role.app), night.getColor(role.app))
        is WidgetPaletteMode.Pinned ->
            WidgetColor.Fixed((if (mode.dark) night else day).getColor(if (mode.dynamic) role.launcher else role.app))
    }

    /**
     * The app's resources under a forced day or night: `values-night` (and
     * `-night-v31`'s wallpaper tones) by choice rather than by whatever the
     * app's own configuration happens to be.
     */
    private fun tone(dark: Boolean): Context {
        val config = Configuration(context.resources.configuration)
        val night = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        return context.createConfigurationContext(config)
    }
}

/**
 * [color] through [method], a view method taking an `int` colour
 * (`setTextColor`, `setColorFilter`). Every API level; [WidgetColor.DayNight]
 * only ever arises on API 31+.
 */
internal fun RemoteViews.setWidgetColor(context: Context, viewId: Int, method: String, color: WidgetColor) {
    when (color) {
        is WidgetColor.Launcher -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Resolved by the launcher, against its own day/night.
            setColor(viewId, method, color.res)
        } else {
            setInt(viewId, method, context.getColor(color.res))
        }
        is WidgetColor.Fixed -> setInt(viewId, method, color.color)
        is WidgetColor.DayNight -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setColorInt(viewId, method, color.day, color.night)
        } else {
            setInt(viewId, method, color.day)
        }
    }
}

/** [color] through [method], a view method taking a `ColorStateList` (`setBackgroundTintList`, an `AnalogClock` hand's tint). */
@RequiresApi(Build.VERSION_CODES.S)
internal fun RemoteViews.setWidgetTint(viewId: Int, method: String, color: WidgetColor) {
    when (color) {
        is WidgetColor.Launcher -> setColorStateList(viewId, method, color.res)
        is WidgetColor.Fixed -> setColorStateList(viewId, method, ColorStateList.valueOf(color.color))
        is WidgetColor.DayNight ->
            setColorStateList(viewId, method, ColorStateList.valueOf(color.day), ColorStateList.valueOf(color.night))
    }
}
