package de.jeanlucmakiola.clockula.ui.common

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.ui.widget.currentLocale as contextLocale
import de.jeanlucmakiola.floret.locale.currentLocale
import java.time.LocalTime
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Honours the user's 12/24-hour setting. Deliberately not unit-tested: it is
 * one platform call. The app's **one** time formatter — the ring screen, the
 * alarm list, the editor and the world clock all read a time through it, so a
 * second `DateFormat.is24HourFormat` call site would be the start of two
 * answers (M5, M8 D17).
 *
 * [withSeconds] is the world clock's "show seconds" (#23): the same two-step,
 * one unit finer — `HH:mm:ss`, or the locale's medium form, which is its short
 * form with the seconds in the place that locale puts them.
 */
@Composable
internal fun rememberLocalTimeFormatter(withSeconds: Boolean = false): (LocalTime) -> String {
    val context = LocalContext.current
    // The locale can change under a running activity, and the 12/24-hour
    // choice rides the same configuration, so both are re-read with it.
    val configuration = LocalConfiguration.current
    val locale = currentLocale()
    val formatter = remember(configuration, locale, withSeconds) {
        DateTimeFormatter.ofPattern(localTimePattern(DateFormat.is24HourFormat(context), locale, withSeconds), locale)
    }
    return remember(formatter) {
        { time -> formatter.format(time) }
    }
}

/**
 * The rule itself, as a pattern: the device's 12/24-hour choice, then the
 * locale's own short form — the same two-step the ring notification already
 * formats with. A pattern rather than a formatter for the screen saver, which
 * splits it around the AM/PM marker to draw that smaller.
 */
internal fun localTimePattern(is24Hour: Boolean, locale: Locale, withSeconds: Boolean = false): String =
    if (is24Hour) {
        if (withSeconds) "HH:mm:ss" else "HH:mm"
    } else {
        val style = if (withSeconds) FormatStyle.MEDIUM else FormatStyle.SHORT
        DateTimeFormatterBuilder.getLocalizedDateTimePattern(null, style, IsoChronology.INSTANCE, locale)
    }

/**
 * The same rule as a formatter, the non-Composable half of
 * [rememberLocalTimeFormatter], for the surfaces outside a composition: the
 * next-alarm widget and the Quick Settings tiles.
 */
internal fun localTimeFormatter(context: Context, withSeconds: Boolean = false): DateTimeFormatter {
    val locale = contextLocale(context)
    return DateTimeFormatter.ofPattern(localTimePattern(DateFormat.is24HourFormat(context), locale, withSeconds), locale)
    }

/** Delegates to [rememberLocalTimeFormatter]. Unchanged for every existing caller. */
@Composable
internal fun rememberAlarmTimeFormatter(): (TimeOfDay) -> String {
    val formatLocalTime = rememberLocalTimeFormatter()
    return remember(formatLocalTime) {
        { time -> formatLocalTime(LocalTime.of(time.hour, time.minute)) }
    }
}
