package de.jeanlucmakiola.clockula.ui.screensaver

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverAlarmDay
import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverDrift
import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverStyle
import de.jeanlucmakiola.clockula.domain.widget.NextAlarmWidgetModel
import de.jeanlucmakiola.clockula.domain.worldclock.DayNight
import de.jeanlucmakiola.clockula.ui.common.localTimePattern
import de.jeanlucmakiola.clockula.ui.worldclock.WorldClockFace
import de.jeanlucmakiola.floret.identity.rememberReduceMotion
import de.jeanlucmakiola.floret.locale.currentLocale
import de.jeanlucmakiola.floret.locale.localizedDateFormatter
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
 * a cut under reduce motion: the old minute fades out where it was as the
 * new one fades in at its new spot. Only a move fades: a new next alarm or
 * a settings change redraws in place.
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
        // The last frame drawn at each spot, so the outgoing copy keeps its
        // own minute while it fades. Two are all a crossfade ever shows.
        val frames = remember { RecentFrames() }
        frames.record(state)
        Crossfade(
            targetState = state.position,
            animationSpec = if (reduceMotion) snap() else tween(ScreenSaverDefaults.MOVE_MILLIS),
            label = "drift",
        ) { position ->
            val current = position == state.position
            val shown = if (current) state else frames[position] ?: state
            // The outgoing minute is only a picture while it fades: a screen
            // reader finds one time on screen, never two.
            val semantics = if (current) Modifier else Modifier.clearAndSetSemantics {}
            Drifting(position, semantics) { Clock(shown, side) }
        }
    }
}

/** The newest two frames by position; older ones have finished fading. */
private class RecentFrames : LinkedHashMap<ScreenSaverDrift.Position, ScreenSaverUiState>() {
    /**
     * Re-inserted, not just replaced, so a spot the clock returns to (the
     * time set back a minute) counts as newest and the frame fading out is
     * never the one evicted.
     */
    fun record(state: ScreenSaverUiState) {
        remove(state.position)
        put(state.position, state)
    }

    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<ScreenSaverDrift.Position, ScreenSaverUiState>?): Boolean =
        size > 2
}

/** Places its one child at [position]'s fractions of the space the child leaves free. */
@Composable
private fun Drifting(position: ScreenSaverDrift.Position, modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier.fillMaxSize()) { measurables, constraints ->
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
    val locale = currentLocale()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        when (state.settings.style) {
            ScreenSaverStyle.DIGITAL -> DigitalTime(state.time.toLocalTime(), state.use24Hour, locale, side)
            ScreenSaverStyle.ANALOG -> AnalogTime(state.time.toLocalTime(), state.use24Hour, locale, side)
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
    // About 0.6em per tabular digit or colon, the marker at its own smaller
    // size, so the readout spans DIGITS_FRACTION of the shorter side at any
    // length — never all of it, or upright on a phone there would be no room
    // left across the screen to drift into.
    val ems = (parts.before.length + parts.after.length + parts.marker.length * MARKER_SCALE)
        .coerceAtLeast(4f) * 0.6f
    val size = minOf(side * DIGITS_FRACTION / ems, side * 0.32f)
    val fontSize = with(LocalDensity.current) { size.toSp() }
    val text = buildAnnotatedString {
        append(parts.before)
        if (parts.marker.isNotEmpty()) {
            withStyle(SpanStyle(fontSize = fontSize * MARKER_SCALE)) { append(parts.marker) }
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

/**
 * The world clock's own face, without its second hand (the screen saver
 * redraws once a minute). The face hides itself from screen readers because
 * on the World clock tab a text readout sits under it; here nothing does, so
 * the face is given the time as its description.
 */
@Composable
private fun AnalogTime(time: LocalTime, use24Hour: Boolean, locale: Locale, side: Dp) {
    val description = remember(time, use24Hour, locale) { timeFormatter(use24Hour, locale).format(time) }
    Box(Modifier.semantics { contentDescription = description }) {
        WorldClockFace(
            time = time,
            dayFraction = DayNight.fractionAt(time),
            modifier = Modifier.size(side * ScreenSaverDefaults.FACE_FRACTION),
            showSecondHand = false,
        )
    }
}

@Composable
private fun NextAlarm(model: NextAlarmWidgetModel, now: LocalDateTime, use24Hour: Boolean, locale: Locale) {
    val (day, time) = remember(model, now.toLocalDate(), use24Hour, locale) { nextAlarmParts(model, now, use24Hour, locale) }
    val label = stringResource(R.string.screen_saver_next_alarm_when, day, time)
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

/** The AM/PM marker's size against the digits'. */
private const val MARKER_SCALE = 0.3f

/** The digital readout's share of the screen's shorter side. */
private const val DIGITS_FRACTION = 0.7f

/** The app's one 12/24-hour rule ([localTimePattern]), so the screen saver never writes a time the alarm list writes differently. */
private fun timeFormatter(use24Hour: Boolean, locale: Locale): DateTimeFormatter =
    DateTimeFormatter.ofPattern(localTimePattern(use24Hour, locale), locale)

/** A time split around its AM/PM marker; [marker] is empty in 24-hour time. */
private data class TimeParts(val before: String, val marker: String, val after: String)

private fun timeParts(time: LocalTime, use24Hour: Boolean, locale: Locale): TimeParts {
    val pattern = localTimePattern(use24Hour, locale)
    val markerAt = markerIndex(pattern)
    if (markerAt < 0) return TimeParts(format(time, pattern, locale), "", "")
    return runCatching {
        TimeParts(
            before = format(time, pattern.substring(0, markerAt), locale),
            marker = format(time, "a", locale),
            after = format(time, pattern.substring(markerAt + 1), locale),
        )
    }.getOrElse { TimeParts(format(time, pattern, locale), "", "") }
}

/** Where the pattern's AM/PM field is, skipping quoted literal text; -1 when it has none. */
private fun markerIndex(pattern: String): Int {
    var quoted = false
    pattern.forEachIndexed { index, char ->
        when {
            char == '\'' -> quoted = !quoted
            !quoted && char == 'a' -> return index
        }
    }
    return -1
}

private fun format(time: LocalTime, pattern: String, locale: Locale): String =
    if (pattern.isBlank()) pattern else DateTimeFormatter.ofPattern(pattern, locale).format(time)

/** The locale's own full weekday-and-date form, "Thursday, October 22". */
private fun dateLabel(now: LocalDateTime, locale: Locale): String =
    localizedDateFormatter(locale, "EEEEMMMMd").format(now)

/**
 * The next alarm as the platform's own screen saver writes it: the short
 * weekday and the time, "Tue 7:00 AM". The weekday is always there, so a
 * time alone can never be read as today's, and an alarm a week or more away
 * carries its date too ([ScreenSaverAlarmDay]), "Thu, Oct 29 7:00 AM". The
 * time follows the app's one 12/24-hour rule, like the big readout above it;
 * the two are joined by a translatable string, so a language can reorder them.
 */
private fun nextAlarmParts(model: NextAlarmWidgetModel, now: LocalDateTime, use24Hour: Boolean, locale: Locale): Pair<String, String> {
    // No date means the fire is within the coming week, on its weekday.
    val today = now.toLocalDate()
    val date = model.date ?: model.dayOfWeek?.let { today.with(TemporalAdjusters.nextOrSame(it)) } ?: today
    val skeleton = if (ScreenSaverAlarmDay.weekdayIsEnough(date, now.toLocalDate())) "EEE" else "EEEMMMd"
    return localizedDateFormatter(locale, skeleton).format(date) to
        timeFormatter(use24Hour, locale).format(LocalTime.of(model.hour, model.minute))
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
