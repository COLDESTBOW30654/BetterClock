package de.jeanlucmakiola.clockula.ui.common

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import de.jeanlucmakiola.clockula.domain.TimeOfDay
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
 */
@Composable
internal fun rememberLocalTimeFormatter(): (LocalTime) -> String {
    val context = LocalContext.current
    // The locale can change under a running activity, and the 12/24-hour
    // choice rides the same configuration, so both are re-read with it.
    val configuration = LocalConfiguration.current
    val locale = currentLocale()
    val formatter = remember(configuration, locale) {
        DateTimeFormatter.ofPattern(localTimePattern(DateFormat.is24HourFormat(context), locale), locale)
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
internal fun localTimePattern(is24Hour: Boolean, locale: Locale): String =
    if (is24Hour) {
        "HH:mm"
    } else {
        DateTimeFormatterBuilder.getLocalizedDateTimePattern(null, FormatStyle.SHORT, IsoChronology.INSTANCE, locale)
    }

/** Delegates to [rememberLocalTimeFormatter]. Unchanged for every existing caller. */
@Composable
internal fun rememberAlarmTimeFormatter(): (TimeOfDay) -> String {
    val formatLocalTime = rememberLocalTimeFormatter()
    return remember(formatLocalTime) {
        { time -> formatLocalTime(LocalTime.of(time.hour, time.minute)) }
    }
}
