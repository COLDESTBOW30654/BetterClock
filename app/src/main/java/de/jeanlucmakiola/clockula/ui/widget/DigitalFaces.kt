package de.jeanlucmakiola.clockula.ui.widget

import android.content.Context
import android.os.Build
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.widget.DigitalClockSettings
import de.jeanlucmakiola.clockula.domain.widget.DigitalClockStyle
import de.jeanlucmakiola.clockula.domain.widget.WidgetColors
import de.jeanlucmakiola.clockula.domain.widget.showsWorldClocks

/** Below this the time is too small to share the card with world-clock rows, so they drop first. */
private const val MIN_TIME_WITH_CITIES = 30f

/** Below this the time drops the date line too. */
private const val MIN_TIME_WITH_DATE = 22f

/**
 * The digital face for [settings] at [widthDp] x [heightDp]. The single
 * builder behind both the placed widget and the config picker's previews
 * (which inflate these same views in-app), so a preview is the real widget —
 * as `analogClockViews` is for the analog one. Every text size and spacing
 * is a fraction of the size, so the face fills the widget at any size
 * instead of sitting at a fixed sp in the middle of it; on a small widget,
 * world clocks and then the date drop out rather than squeezing the time.
 *
 * The time and date are `TextClock`s ticking in the launcher; the time drops
 * the 12-hour AM/PM marker, as the platform's own clock widgets do.
 *
 * The layouts carry the launcher-resolved palette; [colors] other than the
 * defaults re-colour them ([recolor]), on API 31+ only — below that a
 * shape's background tint can't be set through `RemoteViews`, and the config
 * screen doesn't offer them.
 */
internal fun digitalClockViews(
    context: Context,
    settings: DigitalClockSettings,
    cities: List<ClockWidgetCity>,
    widthDp: Float,
    heightDp: Float,
    colors: WidgetColors = WidgetColors(),
): RemoteViews {
    val palette = WidgetPalette(context, colors).takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !it.followsLauncher }
    val views = when (settings.style) {
        DigitalClockStyle.REGULAR, DigitalClockStyle.LIGHT, DigitalClockStyle.BOLD ->
            cardViews(context, settings, cities, widthDp, heightDp, palette)
        DigitalClockStyle.PILL -> pillViews(context, settings.showDate, widthDp, heightDp)
        DigitalClockStyle.STACKED -> stackedViews(context, settings.showDate, minOf(widthDp, heightDp))
    }
    if (palette != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) views.recolor(context, settings.style, palette)
    return views
}

/**
 * [style]'s face in [palette]'s colours: the same roles its layout names
 * (`res/layout/widget_digital_*.xml`), resolved for this instance. City rows
 * are re-coloured as [cardViews] adds them.
 */
@RequiresApi(Build.VERSION_CODES.S)
private fun RemoteViews.recolor(context: Context, style: DigitalClockStyle, palette: WidgetPalette) {
    fun text(viewId: Int, role: WidgetRole) = setWidgetColor(context, viewId, "setTextColor", palette.color(role))
    fun background(viewId: Int, role: WidgetRole) = setWidgetTint(viewId, "setBackgroundTintList", palette.color(role))
    when (style) {
        DigitalClockStyle.REGULAR -> {
            background(R.id.widget_digital_root, WidgetRole.SURFACE)
            text(R.id.widget_digital_time, WidgetRole.ON_SURFACE)
            text(R.id.widget_digital_date, WidgetRole.PRIMARY)
        }
        DigitalClockStyle.LIGHT -> {
            background(R.id.widget_digital_root, WidgetRole.SURFACE)
            text(R.id.widget_digital_time, WidgetRole.PRIMARY)
            text(R.id.widget_digital_date, WidgetRole.ON_SURFACE_VARIANT)
        }
        DigitalClockStyle.BOLD -> {
            background(R.id.widget_digital_root, WidgetRole.PRIMARY_CONTAINER)
            text(R.id.widget_digital_time, WidgetRole.ON_PRIMARY_CONTAINER)
            text(R.id.widget_digital_date, WidgetRole.ON_PRIMARY_CONTAINER)
        }
        DigitalClockStyle.PILL -> {
            background(R.id.widget_digital_time, WidgetRole.PRIMARY_CONTAINER)
            text(R.id.widget_digital_time, WidgetRole.ON_PRIMARY_CONTAINER)
            background(R.id.widget_digital_date, WidgetRole.TERTIARY_CONTAINER)
            text(R.id.widget_digital_date, WidgetRole.ON_TERTIARY_CONTAINER)
        }
        DigitalClockStyle.STACKED -> {
            setWidgetColor(context, R.id.widget_digital_shape, "setColorFilter", palette.color(WidgetRole.TERTIARY_CONTAINER))
            text(R.id.widget_digital_hours, WidgetRole.ON_TERTIARY_CONTAINER)
            text(R.id.widget_digital_minutes, WidgetRole.TERTIARY)
            text(R.id.widget_digital_date, WidgetRole.ON_TERTIARY_CONTAINER)
        }
    }
}

/** The card faces: time, date, then up to three world-clock rows ([palette]'s colours, when re-coloured). */
private fun cardViews(
    context: Context,
    settings: DigitalClockSettings,
    cities: List<ClockWidgetCity>,
    w: Float,
    h: Float,
    palette: WidgetPalette?,
): RemoteViews {
    val (layout, cityLayout, emsWide) = when (settings.style) {
        DigitalClockStyle.LIGHT -> Triple(R.layout.widget_digital_thin, R.layout.widget_digital_city, 2.6f)
        DigitalClockStyle.BOLD -> Triple(R.layout.widget_digital_bold, R.layout.widget_digital_city_on_primary, 2.95f)
        else -> Triple(R.layout.widget_digital_classic, R.layout.widget_digital_city, 2.75f)
    }
    val pad = (minOf(w, h) * 0.1f).coerceIn(10f, 22f)
    val innerW = w - 2 * pad
    val innerH = h - 2 * pad

    // Heights in ems of the time: its own line, the date's (0.3em text), and
    // each city row's (0.3em text) after a small gap.
    fun timeSize(cityCount: Int, date: Boolean): Float {
        val ems = 1.12f + (if (date) 0.42f else 0f) + (if (cityCount > 0) 0.12f + cityCount * 0.44f else 0f)
        return minOf(innerW / emsWide, innerH / ems)
    }
    var cityCount = if (settings.showWorldClocks && settings.style.showsWorldClocks) cities.size else 0
    var showDate = settings.showDate
    while (cityCount > 0 && timeSize(cityCount, showDate) < MIN_TIME_WITH_CITIES) cityCount--
    if (showDate && timeSize(cityCount, true) < MIN_TIME_WITH_DATE) showDate = false
    val time = timeSize(cityCount, showDate)
    val small = (time * 0.3f).coerceAtLeast(10f)
    val px = pxOf(context)

    return RemoteViews(context.packageName, layout).apply {
        setViewPadding(R.id.widget_digital_root, px(pad), px(pad), px(pad), px(pad))
        setTime(context, R.id.widget_digital_time, time)
        setDate(context, R.id.widget_digital_date, showDate, small, "EEEMMMd")
        if (cityCount > 0) {
            setViewVisibility(R.id.widget_digital_cities, View.VISIBLE)
            setViewPadding(R.id.widget_digital_cities, 0, px(time * 0.12f), 0, 0)
            val cityPattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
            cities.take(cityCount).forEachIndexed { index, city ->
                val row = RemoteViews(context.packageName, cityLayout).apply {
                    setTextViewText(R.id.widget_digital_city_name, city.cityName)
                    setTextViewTextSize(R.id.widget_digital_city_name, TypedValue.COMPLEX_UNIT_DIP, small)
                    setString(R.id.widget_digital_city_time, "setTimeZone", city.zoneId)
                    setCharSequence(R.id.widget_digital_city_time, "setFormat12Hour", cityPattern)
                    setCharSequence(R.id.widget_digital_city_time, "setFormat24Hour", cityPattern)
                    setTextViewTextSize(R.id.widget_digital_city_time, TypedValue.COMPLEX_UNIT_DIP, small)
                    // Each row after the first sits a little below the one before.
                    if (index > 0) setViewPadding(R.id.widget_digital_city_name, 0, px(small * 0.4f), 0, 0)
                    if (index > 0) setViewPadding(R.id.widget_digital_city_time, 0, px(small * 0.4f), 0, 0)
                    if (palette != null) {
                        val onPrimary = settings.style == DigitalClockStyle.BOLD
                        val name = if (onPrimary) WidgetRole.ON_PRIMARY_CONTAINER else WidgetRole.ON_SURFACE_VARIANT
                        val time = if (onPrimary) WidgetRole.ON_PRIMARY_CONTAINER else WidgetRole.ON_SURFACE
                        setWidgetColor(context, R.id.widget_digital_city_name, "setTextColor", palette.color(name))
                        setWidgetColor(context, R.id.widget_digital_city_time, "setTextColor", palette.color(time))
                    }
                }
                addView(R.id.widget_digital_cities, row)
            }
        }
    }
}

/** The time in a primary pill, the date in a smaller tertiary pill under it. */
private fun pillViews(context: Context, showDate: Boolean, w: Float, h: Float): RemoteViews {
    // The pill is 2.85em of digits plus 0.5em padding either side, 1.4em tall;
    // the date adds a 0.14em gap and a 0.34em-text pill about 0.6em tall.
    val time = minOf(w * 0.94f / 3.85f, h * 0.94f / (if (showDate) 2.15f else 1.4f))
    val date = time * 0.34f
    val px = pxOf(context)
    return RemoteViews(context.packageName, R.layout.widget_digital_pill).apply {
        setTime(context, R.id.widget_digital_time, time)
        setViewPadding(R.id.widget_digital_time, px(time * 0.5f), px(time * 0.14f), px(time * 0.5f), px(time * 0.14f))
        setDate(context, R.id.widget_digital_date, showDate, date, "EEEMMMd")
        if (showDate) {
            setViewPadding(R.id.widget_digital_date_frame, 0, px(time * 0.14f), 0, 0)
            setViewPadding(R.id.widget_digital_date, px(date * 0.8f), px(date * 0.3f), px(date * 0.8f), px(date * 0.3f))
        } else {
            setViewVisibility(R.id.widget_digital_date_frame, View.GONE)
        }
    }
}

/** Hours over minutes on a Square of [side], sized so both fit inside its rounded corners. */
private fun stackedViews(context: Context, showDate: Boolean, side: Float): RemoteViews {
    val digits = side * (if (showDate) 0.3f else 0.34f)
    val is24 = DateFormat.is24HourFormat(context)
    return RemoteViews(context.packageName, R.layout.widget_digital_stacked).apply {
        setClock(R.id.widget_digital_hours, if (is24) "HH" else "hh", digits)
        setClock(R.id.widget_digital_minutes, "mm", digits)
        setDate(context, R.id.widget_digital_date, showDate, side * 0.075f, "EEEd")
    }
}

/** The main time: `h:mm` / `HH:mm` — the 12-hour form without AM/PM. */
private fun RemoteViews.setTime(context: Context, viewId: Int, sizeDp: Float) =
    setClock(viewId, if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm", sizeDp)

/** One `TextClock` showing [pattern] whatever the 12/24-hour setting — the caller has already picked by it. */
private fun RemoteViews.setClock(viewId: Int, pattern: String, sizeDp: Float) {
    setCharSequence(viewId, "setFormat12Hour", pattern)
    setCharSequence(viewId, "setFormat24Hour", pattern)
    setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_DIP, sizeDp)
}

/**
 * A date-only `TextClock` — no time tokens — so it reads as a date line but
 * still re-renders itself at midnight with no app-side ticking.
 */
private fun RemoteViews.setDate(context: Context, viewId: Int, show: Boolean, sizeDp: Float, skeleton: String) {
    if (!show) {
        setViewVisibility(viewId, View.GONE)
        return
    }
    setClock(viewId, DateFormat.getBestDateTimePattern(currentLocale(context), skeleton), sizeDp)
}

private fun pxOf(context: Context): (Float) -> Int {
    val density = context.resources.displayMetrics.density
    return { dp -> (dp * density).toInt() }
}
