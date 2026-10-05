package de.jeanlucmakiola.clockula.ui.widget

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.annotation.LayoutRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.core.os.ConfigurationCompat
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import androidx.glance.layout.wrapContentSize
import androidx.glance.unit.ColorProvider
import de.jeanlucmakiola.clockula.MainActivity
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.widget.ClockWidgetTapTarget
import de.jeanlucmakiola.clockula.ui.shell.ClockulaDestination
import de.jeanlucmakiola.clockula.domain.widget.WidgetColorTheme
import de.jeanlucmakiola.clockula.domain.widget.WidgetColors
import de.jeanlucmakiola.clockula.ui.theme.ClockulaDarkFallback
import de.jeanlucmakiola.clockula.ui.theme.ClockulaLightFallback
import de.jeanlucmakiola.clockula.ui.shell.ShellNavigation
import de.jeanlucmakiola.floret.glance.FloretGlanceTheme
import de.jeanlucmakiola.floret.glance.WidgetThemeMode
import java.util.Locale

/*
 * The pieces every widget but the analog one is built from — the same
 * patterns `AnalogClockWidgetContent.kt` set:
 *  - colour follows the launcher's day/night and, on API 31+, the wallpaper
 *    by itself ([WidgetTheme]) — unless the instance's own [WidgetColors]
 *    pin a tone or switch the wallpaper's colours off (`WidgetPalette.kt`);
 *  - containers are M3 shapes (`widget_bg_*`, `widget_shape_*`), white
 *    drawables tinted here;
 *  - every size is a fraction of the widget's live `LocalSize` (`SizeMode.Exact`
 *    on each widget), so text and controls grow and shrink with the widget
 *    instead of sitting at a fixed sp in a corner of it.
 */

/**
 * The widgets' colours, per the instance's [LocalWidgetColors]. By default,
 * on API 31+ Glance's own dynamic scheme — resource colours the launcher
 * resolves against its day/night and the wallpaper, the same system tones as
 * the `widget_*` palette the plain-`RemoteViews` faces use — and the app's
 * own fallback schemes below that, or always with wallpaper colours off.
 * Light or Dark pins that one scheme whatever the launcher's day/night.
 */
@Composable
internal fun WidgetTheme(content: @Composable () -> Unit) {
    val colors = LocalWidgetColors.current
    FloretGlanceTheme(
        lightScheme = ClockulaLightFallback,
        darkScheme = ClockulaDarkFallback,
        dynamicColor = colors.wallpaperColors,
        mode = when (colors.theme) {
            WidgetColorTheme.SYSTEM -> WidgetThemeMode.SYSTEM
            WidgetColorTheme.LIGHT -> WidgetThemeMode.LIGHT
            WidgetColorTheme.DARK -> WidgetThemeMode.DARK
        },
        content = content,
    )
}

/**
 * A widget's card: the shared surface colour inside the launcher's own corner
 * radius, and [onClick] for the whole of it.
 */
@Composable
internal fun WidgetCard(
    onClick: Action,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable () -> Unit,
) {
    WidgetTheme {
        val base = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ImageProvider(R.drawable.widget_bg_card), colorFilter = ColorFilter.tint(GlanceTheme.colors.widgetBackground))
        // The drawable already draws the corner; this clips the launcher's own
        // press ripple to it, where the platform has a radius to clip to.
        val clipped = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            base.cornerRadius(android.R.dimen.system_app_widget_background_radius)
        } else {
            base
        }
        Box(modifier = clipped.clickable(onClick), contentAlignment = contentAlignment, content = content)
    }
}

/** [icon] centred on a tinted [shape] — an M3 shape for a badge, a circle or pill for a button. */
@Composable
internal fun ShapedIcon(
    @DrawableRes icon: Int,
    contentDescription: String?,
    width: Dp,
    height: Dp,
    container: ColorProvider,
    content: ColorProvider,
    @DrawableRes shape: Int = R.drawable.widget_bg_circle,
    iconFraction: Float = 0.5f,
    onClick: Action? = null,
) {
    val modifier = GlanceModifier
        .size(width, height)
        .background(ImageProvider(shape), colorFilter = ColorFilter.tint(container))
    Box(
        modifier = if (onClick != null) modifier.clickable(onClick) else modifier,
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = contentDescription,
            modifier = GlanceModifier.size(minOf(width, height) * iconFraction),
            colorFilter = ColorFilter.tint(content),
        )
    }
}

/**
 * A platform `Chronometer` ([layoutRes], ticking in the launcher, not the
 * app) at a proportional [textSizeDp], in [role] — the colour [layoutRes]
 * already sets, which only needs repeating when the instance's colours
 * aren't the launcher's. [base] is in `SystemClock.elapsedRealtime()` time,
 * as `RemoteViews.setChronometer` wants.
 */
@Composable
internal fun WidgetChronometer(@LayoutRes layoutRes: Int, viewId: Int, base: Long, countDown: Boolean, textSizeDp: Float, role: WidgetRole) {
    val context = LocalContext.current
    val palette = WidgetPalette(context, LocalWidgetColors.current)
    val views = RemoteViews(context.packageName, layoutRes).apply {
        setChronometer(viewId, base, null, true)
        setChronometerCountDown(viewId, countDown)
        setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_DIP, textSizeDp)
        if (!palette.followsLauncher) setWidgetColor(context, viewId, "setTextColor", palette.color(role))
    }
    // Without an explicit wrap, Glance lets embedded views fill their
    // parent, and the readout pushes everything after it out of the widget.
    AndroidRemoteViews(remoteViews = views, modifier = GlanceModifier.wrapContentSize())
}

/**
 * A stopped readout ([text] at [textSizeDp], in palette colour [role]):
 * the same padding-free view as [WidgetChronometer]'s, unlike a Glance
 * `Text`, so a readout takes the same height whether it is ticking or not.
 */
@Composable
internal fun WidgetReadout(text: String, textSizeDp: Float, role: WidgetRole) {
    val context = LocalContext.current
    val palette = WidgetPalette(context, LocalWidgetColors.current)
    val views = RemoteViews(context.packageName, R.layout.widget_readout).apply {
        setTextViewText(R.id.widget_readout, text)
        setTextViewTextSize(R.id.widget_readout, TypedValue.COMPLEX_UNIT_DIP, textSizeDp)
        // By default, from API 31 the launcher resolves the colour against
        // its own day/night; before that it can only be resolved here.
        setWidgetColor(context, R.id.widget_readout, "setTextColor", palette.color(role))
    }
    AndroidRemoteViews(remoteViews = views, modifier = GlanceModifier.wrapContentSize())
}

/**
 * [dp] as a Glance text size that stays [dp] whatever the user's font scale:
 * sizes here are already fitted to the widget, and scaling them again would
 * overflow it.
 */
internal fun fittedSp(context: Context, dp: Float): TextUnit = (dp / context.resources.configuration.fontScale).sp

/** A square [Box] of [side], centred in the widget — for faces that are a shape rather than a card. */
@Composable
internal fun CenteredSquare(side: Dp, onClick: Action, content: @Composable () -> Unit) {
    Box(
        modifier = GlanceModifier.fillMaxSize().clickable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        WidgetTheme {
            Box(modifier = GlanceModifier.size(side), contentAlignment = Alignment.Center, content = content)
        }
    }
}

/**
 * Opens the app for [action] — one of the internal actions `MainActivity`
 * answers — from a widget tap. Every widget that opens the app goes through
 * here, so every one lands where it says, whatever the app was showing.
 *
 * `CLEAR_TOP` + `SINGLE_TOP`, not `NEW_TASK` alone: with `NEW_TASK` alone an
 * existing task is only brought forward, and if anything sits on top of
 * `MainActivity` in it — a ringtone or file picker the editor opened, a
 * system settings page — the intent is never delivered (or stacks a second
 * `MainActivity` on it), and the user is shown whatever they left open.
 * These finish anything above `MainActivity` and hand the intent to the
 * running instance's `onNewIntent`, where the shell pops any nested screen
 * back to the asked-for tab (`ShellNavigation.onTabRequested`, #8).
 */
internal fun openAppIntent(context: Context, action: String): Intent =
    Intent(context, MainActivity::class.java)
        .setAction(action)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

/** Opens the app on [target] — the tab a clock widget instance was set to open (#8). */
internal fun clockTapIntent(context: Context, target: ClockWidgetTapTarget): Intent =
    openAppIntent(context, ShellNavigation.showActionOf(target.destination))

/** The shell tab [this] opens. */
internal val ClockWidgetTapTarget.destination: ClockulaDestination
    get() = when (this) {
        ClockWidgetTapTarget.ALARMS -> ClockulaDestination.ALARMS
        ClockWidgetTapTarget.TIMERS -> ClockulaDestination.TIMERS
        ClockWidgetTapTarget.STOPWATCH -> ClockulaDestination.STOPWATCH
        ClockWidgetTapTarget.WORLD_CLOCK -> ClockulaDestination.WORLD_CLOCK
    }

internal fun currentLocale(context: Context): Locale =
    ConfigurationCompat.getLocales(context.resources.configuration).get(0) ?: Locale.getDefault()
