package de.jeanlucmakiola.clockula.ui.screensaver

import android.text.format.DateFormat
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverDrift
import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverStyle
import de.jeanlucmakiola.clockula.domain.widget.NextAlarmWidgetModel
import de.jeanlucmakiola.clockula.domain.worldclock.DayNight
import de.jeanlucmakiola.clockula.ui.worldclock.WorldClockFace
import de.jeanlucmakiola.floret.identity.rememberReduceMotion
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The screen saver itself, as both hosts draw it: the time — numerals or the
 * world clock's dial — the date and the next alarm, on black, at a spot that
 * moves once a minute ([ScreenSaverDrift]) so nothing stays lit in one place.
 * The move is a slow crossfade rather than a slide, as DeskClock's is, and
 * a cut under reduce motion.
 */
@Composable
internal fun ScreenSaverContent(state: ScreenSaverUiState, modifier: Modifier = Modifier) {
    val reduceMotion = rememberReduceMotion()
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(ScreenSaverDefaults.Margin),
    ) {
        // Sized from the screen's shorter side, so the clock is as large in
        // landscape on a bedside dock as it is upright in the hand.
        val side = minOf(maxWidth, maxHeight)
        Crossfade(
            targetState = state.position,
            animationSpec = if (reduceMotion) snap() else tween(ScreenSaverDefaults.MOVE_MILLIS),
            label = "drift",
        ) { position ->
            Drifting(position) { Clock(state, side) }
        }
    }
}

/** Places its one child at [position]'s fractions of the space the child leaves free. */
@Composable
private fun Drifting(position: ScreenSaverDrift.Position, content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val placeable = measurables.single().measure(constraints.copy(minWidth = 0, minHeight = 0))
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place(
                x = ((constraints.maxWidth - placeable.width).coerceAtLeast(0) * position.x).roundToInt(),
                y = ((constraints.maxHeight - placeable.height).coerceAtLeast(0) * position.y).roundToInt(),
            )
        }
    }
}

@Composable
private fun Clock(state: ScreenSaverUiState, side: Dp) {
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.ROOT
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        when (state.settings.style) {
            ScreenSaverStyle.DIGITAL -> DigitalTime(state.time.toLocalTime(), state.use24Hour, locale, side)
            ScreenSaverStyle.ANALOG -> WorldClockFace(
                time = state.time.toLocalTime(),
                dayFraction = DayNight.fractionAt(state.time.toLocalTime()),
                modifier = Modifier.size(side * ScreenSaverDefaults.FACE_FRACTION),
                showSecondHand = false,
            )
        }
        Spacer(Modifier.height(ScreenSaverDefaults.Gap))
        Text(
            text = remember(state.time.toLocalDate(), locale) { dateLabel(state.time, locale) },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.nextAlarm.hasAlarm) {
            Spacer(Modifier.height(ScreenSaverDefaults.Gap / 2))
            NextAlarm(state.nextAlarm, state.time, state.use24Hour, locale)
        }
    }
}

/**
 * The time in numerals, scaled to the screen. In 12-hour time the AM/PM
 * marker is kept — a bedside clock that cannot tell 7 in the morning from 7
 * at night is no use — but drawn small, where the locale's own pattern puts
 * it.
 */
@Composable
private fun DigitalTime(time: LocalTime, use24Hour: Boolean, locale: Locale, side: Dp) {
    val parts = remember(time, use24Hour, locale) { timeParts(time, use24Hour, locale) }
    val digits = parts.before.length + parts.after.length
    // About 0.6em per tabular digit or colon, so the readout fills ~90 % of
    // the shorter side at any length.
    val size = minOf(side * 0.9f / (digits.coerceAtLeast(4) * 0.6f), side * 0.4f)
    val fontSize = with(LocalDensity.current) { size.toSp() }
    val text = buildAnnotatedString {
        append(parts.before)
        if (parts.marker.isNotEmpty()) {
            withStyle(SpanStyle(fontSize = fontSize * 0.3f)) { append(parts.marker) }
        }
        append(parts.after)
    }
    Text(
        text = text,
        style = MaterialTheme.typography.displayLarge.copy(
            fontSize = fontSize,
            lineHeight = fontSize,
            // Thin strokes: fewer lit pixels all night, and the look of a
            // bedside clock rather than a banner.
            fontWeight = FontWeight.Light,
        ),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
private fun NextAlarm(model: NextAlarmWidgetModel, now: LocalDateTime, use24Hour: Boolean, locale: Locale) {
    val label = remember(model, now.toLocalDate(), use24Hour, locale) { nextAlarmLabel(model, now, use24Hour, locale) }
    val description = stringResource(R.string.screen_saver_next_alarm, label)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Icon(
            imageVector = Icons.Rounded.Alarm,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** A time split around its AM/PM marker; [marker] is empty in 24-hour time. */
private data class TimeParts(val before: String, val marker: String, val after: String)

private fun timeParts(time: LocalTime, use24Hour: Boolean, locale: Locale): TimeParts {
    val pattern = DateFormat.getBestDateTimePattern(locale, if (use24Hour) "Hmm" else "hmma")
    val markerAt = pattern.indexOf('a')
    if (markerAt < 0) return TimeParts(format(time, pattern, locale), "", "")
    return runCatching {
        TimeParts(
            before = format(time, pattern.substring(0, markerAt), locale),
            marker = format(time, "a", locale),
            after = format(time, pattern.substring(markerAt + 1), locale),
        )
    }.getOrElse { TimeParts(format(time, pattern, locale), "", "") }
}

private fun format(time: LocalTime, pattern: String, locale: Locale): String =
    if (pattern.isBlank()) pattern else DateTimeFormatter.ofPattern(pattern, locale).format(time)

/** The locale's own full weekday-and-date form, "Thursday, October 22". */
private fun dateLabel(now: LocalDateTime, locale: Locale): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEMMMMd"), locale).format(now)

/**
 * The next alarm as the platform's own screen saver writes it: the short
 * weekday and the time, "Tue 7:00 AM", in the locale's order. The weekday
 * is always there, so a time alone can never be read as today's.
 */
private fun nextAlarmLabel(model: NextAlarmWidgetModel, now: LocalDateTime, use24Hour: Boolean, locale: Locale): String {
    val day = model.dayOfWeek ?: now.dayOfWeek
    val at = now.toLocalDate()
        .with(TemporalAdjusters.nextOrSame(day))
        .atTime(model.hour, model.minute)
    val pattern = DateFormat.getBestDateTimePattern(locale, if (use24Hour) "EEEHmm" else "EEEhmma")
    return DateTimeFormatter.ofPattern(pattern, locale).format(at)
}

private object ScreenSaverDefaults {
    /** Keeps the clock off the very edge, where a curved panel bends it away. */
    val Margin: Dp = 24.dp
    val Gap: Dp = 16.dp

    /** The analog face's share of the screen's shorter side. */
    const val FACE_FRACTION = 0.55f

    /** Slow enough to read as a drift, not a jump. */
    const val MOVE_MILLIS = 1_200
}
