package de.jeanlucmakiola.clockula.domain

import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.time.Instant

/** A local time of day. Always valid; use [clamped] at a data boundary. */
data class TimeOfDay(val hour: Int, val minute: Int) {

    init {
        require(hour in 0..23) { "hour out of range: $hour" }
        require(minute in 0..59) { "minute out of range: $minute" }
    }

    /** Minutes since local midnight, 0..1439. */
    val minutesOfDay: Int get() = hour * 60 + minute

    companion object {
        /** Never throws — out-of-range input is clamped into range. */
        fun clamped(hour: Int, minute: Int): TimeOfDay =
            TimeOfDay(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    }
}

/**
 * The days an alarm repeats on, as a 7-bit mask: bit `n` is ISO day `n + 1`,
 * so Monday is bit 0 and Sunday is bit 6. The constructor is private; every
 * entry point sanitises, so a corrupt stored mask can never widen the set.
 */
@JvmInline
value class RepeatDays private constructor(val mask: Int) {

    /** Iteration order MONDAY..SUNDAY. */
    val days: Set<DayOfWeek>
        get() = DayOfWeek.entries.filterTo(LinkedHashSet()) { it in this }

    val isRepeating: Boolean get() = mask != 0

    operator fun contains(day: DayOfWeek): Boolean = mask and day.bit != 0

    operator fun plus(day: DayOfWeek): RepeatDays = RepeatDays(mask or day.bit)

    operator fun minus(day: DayOfWeek): RepeatDays = RepeatDays(mask and day.bit.inv())

    companion object {
        const val ALL_MASK: Int = 0b111_1111

        val NONE: RepeatDays = RepeatDays(0)
        val EVERY_DAY: RepeatDays = RepeatDays(ALL_MASK)
        val WEEKDAYS: RepeatDays = of(
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
        )
        val WEEKENDS: RepeatDays = of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

        /** Keeps only bits 0..6; never throws. The only way to build one from stored data. */
        fun fromMask(mask: Int): RepeatDays = RepeatDays(mask and ALL_MASK)

        fun of(days: Set<DayOfWeek>): RepeatDays =
            RepeatDays(days.fold(0) { mask, day -> mask or day.bit })

        fun of(vararg days: DayOfWeek): RepeatDays =
            RepeatDays(days.fold(0) { mask, day -> mask or day.bit })

        /** ISO day `n` lives in bit `n - 1`, so `DayOfWeek.value` needs no lookup table. */
        private val DayOfWeek.bit: Int get() = 1 shl (value - 1)
    }
}

/**
 * A run of whole local dates a repeating alarm stays quiet on, both ends
 * inclusive. Dates, not instants: "paused from the 26th to the 28th" means the
 * same three calendar days whatever zone the phone is in when they arrive.
 */
data class PauseRange(val start: LocalDate, val end: LocalDate) {

    init {
        require(!end.isBefore(start)) { "pause ends before it starts: $start..$end" }
    }

    operator fun contains(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(end)

    companion object {
        /** Never throws: the two ends are put in order. */
        fun ordered(a: LocalDate, b: LocalDate): PauseRange =
            if (b.isBefore(a)) PauseRange(b, a) else PauseRange(a, b)
    }
}

/**
 * The dates an alarm can be scheduled on or paused for. Anything outside is
 * corrupt, never a choice: the pickers offer nothing near either end, and
 * keeping clear of `LocalDate`'s own limits means date arithmetic on a stored
 * value can never overflow.
 */
object AlarmDates {
    val MIN: LocalDate = LocalDate.of(2000, 1, 1)
    val MAX: LocalDate = LocalDate.of(9999, 12, 31)

    fun isValid(date: LocalDate): Boolean = !date.isBefore(MIN) && !date.isAfter(MAX)
}

/** The optional barrier between a ringing alarm and dismissing it. */
enum class DismissChallenge { NONE, MATH, HOLD }

/**
 * One alarm as the app sees it. The nullable fields are **overrides**: null
 * means "inherit [ClockDefaults]". Resolve with [resolveSettings].
 */
data class Alarm(
    val id: Long,
    val time: TimeOfDay,
    val label: String,
    val enabled: Boolean,
    val repeatDays: RepeatDays,
    val skipNextOccurrence: Boolean,
    val ringtoneUri: String?,
    val vibrate: Boolean?,
    val snoozeMinutes: Int?,
    val snoozeLimit: Int?,
    val volumeRampSeconds: Int?,
    val dismissChallenge: DismissChallenge?,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** A transient alarm the `AlarmClock` contract asked for: deleted once its cycle closes (M9 D10). */
    val deleteAfterUse: Boolean,
    /**
     * A one-shot alarm's date: it rings on this local date and not before.
     * Only ever set on a non-repeating alarm — picking a repeat day clears it.
     */
    val scheduledDate: LocalDate? = null,
    /** A repeating alarm's holiday: no occurrence on these dates. Only ever set on a repeating alarm. */
    val pause: PauseRange? = null,
    /** 统一的重复规则（单次 / 星期 / 智能工作日 / 智能休息日 / 积木自定义）。默认由 [repeatDays] 推导。 */
    val repeatRule: RepeatRule = RepeatRule.fromLegacy(repeatDays),
    /** 是否应用「总闹钟高级自定义」全局规则（默认开启）。 */
    val useGlobalRules: Boolean = true,
    /** 若非空，表示该闹钟曾被指定名称的全局规则停用（用户手动开启后自动清空）。 */
    val disabledByGlobalRule: String? = null,
) {
    /** 唯一可靠的重复判定入口（覆盖星期、智能模式与自定义积木规则）。 */
    val isRepeating: Boolean get() = repeatRule.isRepeating
}

/** Everything needed to create an alarm; the repository supplies id and timestamps. */
data class AlarmDraft(
    val time: TimeOfDay,
    val label: String = "",
    val enabled: Boolean = true,
    val repeatDays: RepeatDays = RepeatDays.NONE,
    val ringtoneUri: String? = null,
    val vibrate: Boolean? = null,
    val snoozeMinutes: Int? = null,
    val snoozeLimit: Int? = null,
    val volumeRampSeconds: Int? = null,
    val dismissChallenge: DismissChallenge? = null,
    val deleteAfterUse: Boolean = false,
    val repeatRule: RepeatRule = RepeatRule.fromLegacy(repeatDays),
    val useGlobalRules: Boolean = true,
)

/** An alarm's overrides resolved against the app defaults — no nullables left. */
data class AlarmSettings(
    val ringtoneUri: String?,
    val vibrate: Boolean,
    val snoozeMinutes: Int,
    val snoozeLimit: Int,
    val volumeRampSeconds: Int,
    val dismissChallenge: DismissChallenge,
)

/**
 * `?:` throughout, never `takeIf`/truthiness: a stored `false` is a choice the
 * user made, not an absent value.
 */
fun Alarm.resolveSettings(defaults: ClockDefaults): AlarmSettings = AlarmSettings(
    ringtoneUri = ringtoneUri ?: defaults.alarmRingtoneUri,
    vibrate = vibrate ?: defaults.vibrate,
    snoozeMinutes = snoozeMinutes ?: defaults.snoozeMinutes,
    snoozeLimit = snoozeLimit ?: defaults.snoozeLimit,
    volumeRampSeconds = volumeRampSeconds ?: defaults.volumeRampSeconds,
    dismissChallenge = dismissChallenge ?: defaults.dismissChallenge,
)
