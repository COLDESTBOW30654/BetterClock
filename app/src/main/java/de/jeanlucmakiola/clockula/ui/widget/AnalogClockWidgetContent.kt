package de.jeanlucmakiola.clockula.ui.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.widget.AnalogClockStyle
import de.jeanlucmakiola.clockula.domain.widget.ClockWidgetTapTarget
import de.jeanlucmakiola.clockula.domain.widget.WidgetColors
import de.jeanlucmakiola.clockula.domain.widget.parseAnalogClockStyle
import de.jeanlucmakiola.clockula.domain.widget.parseClockWidgetTapTarget
import de.jeanlucmakiola.clockula.widget.WIDGET_ANALOG_STYLE_KEY
import de.jeanlucmakiola.clockula.widget.WIDGET_TAP_TARGET_KEY

/** Reads this instance's own [AnalogClockStyle] and tap target reactively, then renders [AnalogClockWidgetContent]. */
@Composable
fun AnalogClockWidgetRoot() {
    val prefs = currentState<Preferences>()
    AnalogClockWidgetContent(
        style = parseAnalogClockStyle(prefs[WIDGET_ANALOG_STYLE_KEY]),
        tapTarget = parseClockWidgetTapTarget(prefs[WIDGET_TAP_TARGET_KEY]),
    )
}

/**
 * The analog widget's content: [style]'s dial/overlay ([analogClockViews])
 * floating directly on the home screen, not on a card, the way a platform
 * clock widget looks. Its colours are the analog palette resources
 * (`res/values/colors.xml` and its night/v31 variants), so it follows the launcher's day/night and, on
 * API 31+, the wallpaper by itself — unless the instance's [LocalWidgetColors]
 * say otherwise. A tap opens [tapTarget]'s tab.
 */
@Composable
fun AnalogClockWidgetContent(style: AnalogClockStyle, tapTarget: ClockWidgetTapTarget) {
    val context = LocalContext.current
    Box(
        modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity(clockTapIntent(context, tapTarget))),
        contentAlignment = Alignment.Center,
    ) {
        AnalogFace(style)
    }
}

/**
 * The `AnalogClock` layouts fill whatever they're given (`match_parent`), so
 * *this* is what actually sizes the dial: the smaller of the widget's live
 * placed width/height, read from [LocalSize].
 */
@Composable
private fun AnalogFace(style: AnalogClockStyle) {
    val context = LocalContext.current
    val size = LocalSize.current
    val side = minOf(size.width, size.height)
    Box(modifier = GlanceModifier.size(side)) {
        AndroidRemoteViews(
            remoteViews = analogClockViews(context, style, side.value, LocalWidgetColors.current),
            modifier = GlanceModifier.fillMaxSize(),
        )
    }
}

/**
 * What sits on an analog dial besides the hands — picks the layout. [DAY] is
 * the 12/9/6 numerals plus a day pill at three; [DATE_PILL] is that layout
 * with the numerals hidden and the full date ("Fri 2") in the pill.
 */
private enum class AnalogOverlay { NONE, NUMERALS, DAY, DATE_PILL }

private fun AnalogClockStyle.dial(): Int = when (this) {
    AnalogClockStyle.ROUND, AnalogClockStyle.NUMERAL, AnalogClockStyle.BADGE -> R.drawable.widget_analog_dial_round
    AnalogClockStyle.COOKIE -> R.drawable.widget_analog_dial_cookie
    AnalogClockStyle.CLOVER -> R.drawable.widget_analog_dial_clover
    AnalogClockStyle.PETAL -> R.drawable.widget_analog_dial_petal
    AnalogClockStyle.SUNNY -> R.drawable.widget_analog_dial_sunny
    AnalogClockStyle.SQUARE -> R.drawable.widget_analog_dial_square
    AnalogClockStyle.SCALLOP -> R.drawable.widget_analog_dial_scallop
}

/** The hour/minute hand drawables a style wears (`res/drawable/widget_analog_{hour,minute}_*`). */
private enum class AnalogHands(@DrawableRes val hour: Int, @DrawableRes val minute: Int) {
    CAPSULE(R.drawable.widget_analog_hour_hand, R.drawable.widget_analog_minute_hand),
    BOLD(R.drawable.widget_analog_hour_bold, R.drawable.widget_analog_minute_bold),
    SLIM(R.drawable.widget_analog_hour_slim, R.drawable.widget_analog_minute_slim),
    LOLLIPOP(R.drawable.widget_analog_hour_lollipop, R.drawable.widget_analog_minute_lollipop),
}

private fun AnalogClockStyle.hands(): AnalogHands = when (this) {
    AnalogClockStyle.ROUND, AnalogClockStyle.BADGE, AnalogClockStyle.SCALLOP -> AnalogHands.CAPSULE
    AnalogClockStyle.COOKIE, AnalogClockStyle.SQUARE -> AnalogHands.BOLD
    AnalogClockStyle.NUMERAL, AnalogClockStyle.CLOVER -> AnalogHands.SLIM
    AnalogClockStyle.SUNNY, AnalogClockStyle.PETAL -> AnalogHands.LOLLIPOP
}

/** What a style's seconds hand is, if it has one at all. */
private sealed interface AnalogSeconds {
    data object None : AnalogSeconds

    /** A dot alone; the drawable fixes its size and orbit. */
    data class Dot(@DrawableRes val drawable: Int) : AnalogSeconds

    /** Google Clock's: a dot plus the date opposite it. */
    data class DotAndDate(@DrawableRes val dot: Int) : AnalogSeconds
}

private fun AnalogClockStyle.seconds(): AnalogSeconds = when (this) {
    AnalogClockStyle.ROUND, AnalogClockStyle.NUMERAL, AnalogClockStyle.BADGE,
    AnalogClockStyle.CLOVER -> AnalogSeconds.None
    AnalogClockStyle.SUNNY -> AnalogSeconds.Dot(R.drawable.widget_analog_second_dot)
    AnalogClockStyle.SQUARE -> AnalogSeconds.Dot(R.drawable.widget_analog_second_dot_bold)
    AnalogClockStyle.PETAL -> AnalogSeconds.Dot(R.drawable.widget_analog_second_dot_petal)
    AnalogClockStyle.COOKIE -> AnalogSeconds.DotAndDate(R.drawable.widget_analog_second_dot_dated)
    AnalogClockStyle.SCALLOP -> AnalogSeconds.DotAndDate(R.drawable.widget_analog_second_dot_scallop)
}

/** The palette role a style's dial drawable is filled with (`res/drawable/widget_analog_dial_*`). */
private fun AnalogClockStyle.dialRole(): WidgetRole = when (this) {
    AnalogClockStyle.ROUND, AnalogClockStyle.NUMERAL, AnalogClockStyle.BADGE,
    AnalogClockStyle.SCALLOP -> WidgetRole.ANALOG_DIAL_FILL
    AnalogClockStyle.COOKIE, AnalogClockStyle.CLOVER -> WidgetRole.ANALOG_DIAL_PRIMARY
    AnalogClockStyle.PETAL, AnalogClockStyle.SUNNY, AnalogClockStyle.SQUARE -> WidgetRole.ANALOG_DIAL_TERTIARY
}

private fun AnalogClockStyle.overlay(): AnalogOverlay = when (this) {
    AnalogClockStyle.NUMERAL, AnalogClockStyle.CLOVER -> AnalogOverlay.NUMERALS
    AnalogClockStyle.BADGE -> AnalogOverlay.DAY
    AnalogClockStyle.PETAL -> AnalogOverlay.DATE_PILL
    AnalogClockStyle.ROUND, AnalogClockStyle.COOKIE, AnalogClockStyle.SUNNY,
    AnalogClockStyle.SCALLOP, AnalogClockStyle.SQUARE -> AnalogOverlay.NONE
}

/**
 * The analog face for [style] at a [sideDp]-square size. The single builder
 * behind both the placed widget and the config picker's previews (which
 * inflate these same views in-app), so a preview is the real widget.
 * Numerals, badge and their insets are fractions of [sideDp], so they grow
 * and shrink with the dial instead of staying at a fixed sp/dp.
 *
 * [colors] other than the defaults re-colour the face ([recolor]) on API
 * 31+ only: below that `AnalogClock`'s hands can be neither swapped nor
 * tinted, so a pinned tone would leave them in the launcher's, and the
 * config screen doesn't offer it.
 */
internal fun analogClockViews(
    context: Context,
    style: AnalogClockStyle,
    sideDp: Float,
    colors: WidgetColors = WidgetColors(),
): RemoteViews {
    val palette = WidgetPalette(context, colors)
    val overlay = style.overlay()
    val layoutRes = when (overlay) {
        AnalogOverlay.NONE -> R.layout.widget_analog_plain
        AnalogOverlay.NUMERALS -> R.layout.widget_analog_numeral
        AnalogOverlay.DAY, AnalogOverlay.DATE_PILL -> R.layout.widget_analog_badge
    }
    val density = context.resources.displayMetrics.density
    fun frac(f: Float): Int = (sideDp * f * density).toInt()
    return RemoteViews(context.packageName, layoutRes).apply {
        setImageViewResource(R.id.widget_analog_dial, style.dial())
        // `AnalogClock`'s hand setters (and its seconds hand at all) only
        // exist from API 31; before that every style keeps the layout's
        // capsule hands and no seconds.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val hands = style.hands()
            setIcon(R.id.widget_clock_analog, "setHourHand", Icon.createWithResource(context, hands.hour))
            setIcon(R.id.widget_clock_analog, "setMinuteHand", Icon.createWithResource(context, hands.minute))
            when (val seconds = style.seconds()) {
                AnalogSeconds.None -> Unit
                is AnalogSeconds.Dot ->
                    setIcon(R.id.widget_clock_analog, "setSecondHand", Icon.createWithResource(context, seconds.drawable))
                is AnalogSeconds.DotAndDate -> {
                    setIcon(R.id.widget_clock_analog, "setSecondHand", Icon.createWithResource(context, seconds.dot))
                    // Only the plain layout has the date clock, and only
                    // plain faces are dated.
                    setViewVisibility(R.id.widget_clock_analog_date, View.VISIBLE)
                    setIcon(R.id.widget_clock_analog_date, "setSecondHand", Icon.createWithBitmap(dateHand(context)))
                    setWidgetTint(R.id.widget_clock_analog_date, "setSecondHandTintList", palette.color(WidgetRole.ANALOG_DATE))
                }
            }
            if (!palette.followsLauncher) recolor(context, style, overlay, palette)
        }
        if (overlay == AnalogOverlay.NONE) return@apply
        val inset = frac(0.07f)
        val numerals = if (overlay == AnalogOverlay.DATE_PILL) emptyList() else buildList {
            add(R.id.widget_analog_numeral_12 to intArrayOf(0, inset, 0, 0))
            add(R.id.widget_analog_numeral_6 to intArrayOf(0, 0, 0, inset))
            add(R.id.widget_analog_numeral_9 to intArrayOf(inset, 0, 0, 0))
            if (overlay == AnalogOverlay.NUMERALS) add(R.id.widget_analog_numeral_3 to intArrayOf(0, 0, inset, 0))
        }
        numerals.forEach { (id, p) ->
            setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, sideDp * 0.15f)
            setViewPadding(id, p[0], p[1], p[2], p[3])
        }
        if (overlay == AnalogOverlay.DATE_PILL) {
            listOf(R.id.widget_analog_numeral_12, R.id.widget_analog_numeral_6, R.id.widget_analog_numeral_9)
                .forEach { setViewVisibility(it, View.GONE) }
        }
        if (overlay == AnalogOverlay.DAY || overlay == AnalogOverlay.DATE_PILL) {
            val skeleton = if (overlay == AnalogOverlay.DAY) "EEE" else "EEEd"
            val pattern = DateFormat.getBestDateTimePattern(currentLocale(context), skeleton)
            setCharSequence(R.id.widget_analog_badge_day, "setFormat12Hour", pattern)
            setCharSequence(R.id.widget_analog_badge_day, "setFormat24Hour", pattern)
            setTextViewTextSize(R.id.widget_analog_badge_day, TypedValue.COMPLEX_UNIT_DIP, sideDp * 0.075f)
            setViewPadding(R.id.widget_analog_badge_day, frac(0.045f), frac(0.02f), frac(0.045f), frac(0.02f))
            // Petal's rim dips in between its lobes, so its pill sits further in.
            val edgeInset = if (overlay == AnalogOverlay.DAY) 0.06f else 0.1f
            setViewPadding(R.id.widget_analog_badge_frame, 0, 0, frac(edgeInset), 0)
        }
    }
}

/**
 * [style]'s face in [palette]'s colours: the dial, each hand and the
 * overlay, in the same roles their drawables and layouts name. A hand takes
 * one tint, so the slim minute hand's two-tone cap comes out in the minute
 * colour throughout.
 */
@RequiresApi(Build.VERSION_CODES.S)
private fun RemoteViews.recolor(context: Context, style: AnalogClockStyle, overlay: AnalogOverlay, palette: WidgetPalette) {
    setWidgetColor(context, R.id.widget_analog_dial, "setColorFilter", palette.color(style.dialRole()))
    setWidgetTint(R.id.widget_clock_analog, "setHourHandTintList", palette.color(WidgetRole.ANALOG_HAND_HOUR))
    setWidgetTint(R.id.widget_clock_analog, "setMinuteHandTintList", palette.color(WidgetRole.ANALOG_HAND_MINUTE))
    if (style.seconds() != AnalogSeconds.None) {
        setWidgetTint(R.id.widget_clock_analog, "setSecondHandTintList", palette.color(WidgetRole.ANALOG_SECOND))
    }
    val numerals = when (overlay) {
        AnalogOverlay.NONE, AnalogOverlay.DATE_PILL -> emptyList()
        AnalogOverlay.NUMERALS -> listOf(R.id.widget_analog_numeral_12, R.id.widget_analog_numeral_3, R.id.widget_analog_numeral_6, R.id.widget_analog_numeral_9)
        AnalogOverlay.DAY -> listOf(R.id.widget_analog_numeral_12, R.id.widget_analog_numeral_6, R.id.widget_analog_numeral_9)
    }
    numerals.forEach { setWidgetColor(context, it, "setTextColor", palette.color(WidgetRole.ANALOG_NUMERAL)) }
    if (overlay == AnalogOverlay.DAY || overlay == AnalogOverlay.DATE_PILL) {
        setWidgetTint(R.id.widget_analog_badge_day, "setBackgroundTintList", palette.color(WidgetRole.ANALOG_BADGE_PILL))
        setWidgetColor(context, R.id.widget_analog_badge_day, "setTextColor", palette.color(WidgetRole.ANALOG_BADGE_PILL_TEXT))
    }
}

/**
 * The date half of Google Clock's seconds hand: today's date ("Fri 2")
 * opposite the seconds dot, on the layout's separate date clock. Text cannot
 * live in a vector drawable, so this hand is a bitmap — an alpha mask, tinted by
 * `setSecondHandTintList` in the launcher so it still follows day/night.
 * It is redrawn at midnight and on a clock or zone change
 * (`widget/AnalogDateRefresh.kt`).
 */
private fun dateHand(context: Context): Bitmap {
    val px = 360
    val unit = px / 100f
    val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ALPHA_8)
    // 360px at 120dpi reads as 480dp — the intrinsic size every other hand
    // and the dial share, so `AnalogClock` scales them all alike. Kept to
    // 360px (and alpha-only) so the bitmap stays small in the RemoteViews.
    bitmap.density = 120
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.textSize = 9.5f * unit
    paint.typeface = Typeface.create(Typeface.DEFAULT, 600, false)
    paint.textAlign = Paint.Align.CENTER
    val pattern = DateFormat.getBestDateTimePattern(currentLocale(context), "EEEd")
    val date = DateFormat.format(pattern, System.currentTimeMillis()).toString()
    val metrics = paint.fontMetrics
    // Centred at radius 33, so the text stays inside the dated faces'
    // notches (41+) even at its corners.
    val dateY = 83 * unit
    // Drawn upside down here, below the pivot, so it reads upright when the
    // hand carries it over the top of the dial — where it is read most.
    canvas.rotate(180f, 50 * unit, dateY)
    canvas.drawText(date, 50 * unit, dateY - (metrics.ascent + metrics.descent) / 2, paint)
    return bitmap
}
