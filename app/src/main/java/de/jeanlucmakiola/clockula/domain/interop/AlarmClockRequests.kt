package de.jeanlucmakiola.clockula.domain.interop

import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import java.time.DayOfWeek
import kotlin.time.Duration.Companion.seconds

/** The validator: every range, type and sentinel rule of the contract (M9 D5–D9, D12). */
object AlarmClockRequests {
    /** Pure and **total**: never throws, whatever [extras] holds. */
    fun parse(action: String?, dataUri: String?, extras: IntentExtras): AlarmClockRequest =
        when (action) {
            AlarmClockContract.ACTION_SET_ALARM -> setAlarm(extras)
            AlarmClockContract.ACTION_SET_TIMER -> setTimer(extras)
            AlarmClockContract.ACTION_SHOW_ALARMS -> AlarmClockRequest.Show(InteropSurface.ALARMS)
            AlarmClockContract.ACTION_SHOW_TIMERS -> AlarmClockRequest.Show(InteropSurface.TIMERS)
            AlarmClockContract.ACTION_DISMISS_ALARM ->
                AlarmClockRequest.DismissAlarm(search(dataUri, extras))
            AlarmClockContract.ACTION_DISMISS_TIMER ->
                AlarmClockRequest.DismissTimer(timerSearch(dataUri))
            AlarmClockContract.ACTION_SNOOZE_ALARM -> AlarmClockRequest.SnoozeAlarm(
                // Clamped, not dropped: the alarm is sounding *now*, and
                // refusing a 1 000-minute snooze by leaving it ringing is
                // strictly worse than granting a 60-minute one (D5).
                extras.int(AlarmClockContract.EXTRA_ALARM_SNOOZE_DURATION)
                    ?.coerceIn(InteropLimits.SNOOZE_MINUTES),
            )
            // An action we do not answer opens nothing and writes nothing (D24).
            else -> AlarmClockRequest.Unsupported
        }

    private fun setAlarm(extras: IntentExtras): AlarmClockRequest.SetAlarm {
        val days = repeatDays(extras)
        val spec = AlarmSpec(
            // A value that decides when something will ring in the future is
            // **dropped** when it is out of range, never clamped: clamping hour
            // 25 to 23 sets an enabled alarm for an hour nobody chose (D5). A
            // repeat none of which survived drops the time too, so the user
            // sees the alarm rather than a one-shot they did not ask for (D8).
            time = if (days.usable) timeOfDay(extras) else null,
            repeatDays = days.value,
            label = InteropText.label(extras.string(AlarmClockContract.EXTRA_MESSAGE)),
            ringtoneUri = InteropText.ringtoneUri(extras.string(AlarmClockContract.EXTRA_RINGTONE)),
            // Absent **inherits** rather than assuming true: the contract's
            // "default is true" describes the effective behaviour, and
            // `ClockDefaults.vibrate` is already true.
            vibrate = extras.boolean(AlarmClockContract.EXTRA_VIBRATE),
        )
        return AlarmClockRequest.SetAlarm(
            spec = spec,
            // The contract ignores SKIP_UI when the time is missing, and so do we.
            skipUi = spec.isComplete && extras.boolean(AlarmClockContract.EXTRA_SKIP_UI) == true,
        )
    }

    private fun timeOfDay(extras: IntentExtras): TimeOfDay? {
        val hour = extras.int(AlarmClockContract.EXTRA_HOUR)
            ?.takeIf { it in InteropLimits.HOURS }
            ?: return null
        val minute = minute(extras) ?: return null
        return TimeOfDay(hour, minute)
    }

    /** Absent ⇒ 0, the contract's own default. Present and unusable ⇒ null, which drops the time. */
    private fun minute(extras: IntentExtras): Int? =
        if (!extras.has(AlarmClockContract.EXTRA_MINUTES)) {
            0
        } else {
            extras.int(AlarmClockContract.EXTRA_MINUTES)?.takeIf { it in InteropLimits.MINUTES }
        }

    /**
     * [usable] is false only when the caller sent a **non-empty** repeat list
     * and none of it survived: a repeating alarm silently becoming a one-shot is
     * a missed alarm next week. An absent list, an empty one, or one of the
     * wrong type is a one-shot the caller asked for (D8).
     */
    private data class Repeat(val value: RepeatDays, val usable: Boolean)

    private fun repeatDays(extras: IntentExtras): Repeat {
        val raw = extras.intList(AlarmClockContract.EXTRA_DAYS) ?: return Repeat(RepeatDays.NONE, true)
        val days = raw.mapNotNull(::dayOfWeek).toSet()
        if (days.isNotEmpty()) return Repeat(RepeatDays.of(days), true)
        // The count of what was **sent**, not of what survived the type
        // filter: a list of `["mon", "tue"]` survives as nothing, and reading
        // that as "the caller asked for a one-shot" is the very substitution
        // D8 forbids. Only an explicitly empty list is a one-shot.
        val sent = extras.listSize(AlarmClockContract.EXTRA_DAYS) ?: 0
        return Repeat(RepeatDays.NONE, sent == 0)
    }

    /**
     * `java.util.Calendar`'s constants, translated at the intent boundary and
     * nowhere else (`ARCHITECTURE.md` §4): Sunday = 1 … Saturday = 7.
     */
    private fun dayOfWeek(calendarDay: Int): DayOfWeek? = when (calendarDay) {
        1 -> DayOfWeek.SUNDAY
        in 2..7 -> DayOfWeek.of(calendarDay - 1)
        else -> null
    }

    private fun setTimer(extras: IntentExtras): AlarmClockRequest.SetTimer {
        val length = extras.int(AlarmClockContract.EXTRA_LENGTH)
            ?.takeIf { it in InteropLimits.TIMER_SECONDS }
            ?.seconds
        return AlarmClockRequest.SetTimer(
            length = length,
            label = InteropText.label(extras.string(AlarmClockContract.EXTRA_MESSAGE)),
            skipUi = length != null && extras.boolean(AlarmClockContract.EXTRA_SKIP_UI) == true,
        )
    }

    /**
     * No URI ⇒ every expired timer, which is what the contract asks for. A URI
     * that names no timer of ours is **not** the same thing: widening it to
     * "all of them" would let one mistyped id dismiss — and, for a transient
     * timer, delete — every expired timer the user had left standing.
     */
    private fun timerSearch(dataUri: String?): TimerSearch = when {
        dataUri.isNullOrBlank() -> TimerSearch.AllExpired
        else -> InteropDeepLinks.timerId(dataUri)?.let(TimerSearch::ById) ?: TimerSearch.Unusable
    }

    /**
     * The data URI wins over the search mode, as the contract says (D12) — and
     * it wins even when we cannot read it. "No URI" and "a URI naming no alarm
     * of ours" are different questions, and answering the second with the
     * unspecified search's "every enabled alarm" would dismiss alarms the
     * caller never named.
     */
    private fun search(dataUri: String?, extras: IntentExtras): AlarmSearch {
        if (!dataUri.isNullOrBlank()) {
            return InteropDeepLinks.alarmId(dataUri)?.let(AlarmSearch::ById) ?: AlarmSearch.Unusable
        }
        val mode = extras.string(AlarmClockContract.EXTRA_ALARM_SEARCH_MODE)
            ?: return AlarmSearch.Unspecified
        return when (mode) {
            AlarmClockContract.SEARCH_MODE_NEXT -> AlarmSearch.Next
            AlarmClockContract.SEARCH_MODE_ALL -> AlarmSearch.All
            AlarmClockContract.SEARCH_MODE_LABEL -> label(extras)
            AlarmClockContract.SEARCH_MODE_TIME -> atTime(extras)
            else -> AlarmSearch.Unusable
        }
    }

    private fun label(extras: IntentExtras): AlarmSearch {
        val phrase = InteropText.label(extras.string(AlarmClockContract.EXTRA_MESSAGE))
        return if (phrase.isEmpty()) AlarmSearch.Unusable else AlarmSearch.ByLabel(phrase)
    }

    /**
     * `EXTRA_IS_PM` is consulted only when the hour is **ambiguous**: 13..23 is
     * a 24-hour reading and wins over a contradictory flag. A 0..12 hour with no
     * flag is the case the contract calls ambiguous and says to "ask for
     * clarification" — both readings become candidates, so the question only
     * ever reaches the user when the data cannot settle it (D12).
     */
    private fun atTime(extras: IntentExtras): AlarmSearch {
        val hour = extras.int(AlarmClockContract.EXTRA_HOUR)
            ?.takeIf { it in InteropLimits.HOURS }
            ?: return AlarmSearch.Unusable
        // We do not scan every hour of the day for a matching minute.
        val minute = minute(extras) ?: return AlarmSearch.Unusable
        val isPm = extras.boolean(AlarmClockContract.EXTRA_IS_PM)

        if (hour > 12) return AlarmSearch.AtTime(hour * 60 + minute, null)
        if (isPm != null) {
            val hour24 = when {
                hour == 12 -> if (isPm) 12 else 0
                isPm -> hour + 12
                else -> hour
            }
            return AlarmSearch.AtTime(hour24 * 60 + minute, null)
        }
        return AlarmSearch.AtTime(hour * 60 + minute, ((hour + 12) % 24) * 60 + minute)
    }
}
