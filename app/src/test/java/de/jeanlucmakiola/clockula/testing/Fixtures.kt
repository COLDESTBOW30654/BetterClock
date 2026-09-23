package de.jeanlucmakiola.clockula.testing

import de.jeanlucmakiola.clockula.data.alarms.AlarmEntity
import de.jeanlucmakiola.clockula.data.stopwatch.LapEntity
import de.jeanlucmakiola.clockula.data.timers.TimerEntity
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockEntity
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.alarm.AlarmRingState
import de.jeanlucmakiola.clockula.domain.alarm.FireSource
import de.jeanlucmakiola.clockula.domain.alarm.UpcomingAlarm
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The one wall-clock instant every fixture is anchored on. */
val T0: Instant = Instant.fromEpochMilliseconds(1_700_000_000_000L)

/**
 * Every field a distinct, non-default value, so a mapper that crosses two
 * fields over cannot pass by coincidence.
 */
fun fullAlarmEntity(): AlarmEntity = AlarmEntity(
    id = 42L,
    hour = 7,
    minute = 5,
    label = "Gym",
    enabled = true,
    repeatDays = 31,
    skipNextOccurrence = true,
    ringtoneUri = "content://media/42",
    vibrate = false,
    snoozeMinutes = 7,
    snoozeLimit = 2,
    volumeRampSeconds = 30,
    dismissChallenge = "MATH",
    createdAt = 1_700_000_000_000L,
    updatedAt = 1_700_000_060_000L,
)

fun fullAlarm(): Alarm = Alarm(
    id = 42L,
    time = TimeOfDay(7, 5),
    label = "Gym",
    enabled = true,
    repeatDays = RepeatDays.WEEKDAYS,
    skipNextOccurrence = true,
    ringtoneUri = "content://media/42",
    vibrate = false,
    snoozeMinutes = 7,
    snoozeLimit = 2,
    volumeRampSeconds = 30,
    dismissChallenge = DismissChallenge.MATH,
    createdAt = Instant.fromEpochMilliseconds(1_700_000_000_000L),
    updatedAt = Instant.fromEpochMilliseconds(1_700_000_060_000L),
    deleteAfterUse = false,
)

fun runningTimerEntity(): TimerEntity = TimerEntity(
    id = 7L,
    label = "Pasta",
    durationMillis = 300_000L,
    state = "RUNNING",
    remainingMillis = 200_000L,
    startedAtElapsedRealtimeMillis = 1_000_000L,
    endsAtElapsedRealtimeMillis = 1_300_000L,
    endsAtWallClockMillis = 1_700_000_300_000L,
    ringtoneUri = "content://media/7",
    sortOrder = 3,
    createdAt = 1_700_000_000_000L,
    updatedAt = 1_700_000_060_000L,
)

fun runningTimer(): Timer = Timer(
    id = 7L,
    label = "Pasta",
    duration = 5.minutes,
    state = TimerState.RUNNING,
    remaining = 200.seconds,
    startedAtElapsedRealtime = 1_000.seconds,
    endsAtElapsedRealtime = 1_300.seconds,
    endsAtWallClock = Instant.fromEpochMilliseconds(1_700_000_300_000L),
    ringtoneUri = "content://media/7",
    sortOrder = 3,
    createdAt = Instant.fromEpochMilliseconds(1_700_000_000_000L),
    updatedAt = Instant.fromEpochMilliseconds(1_700_000_060_000L),
    deleteAfterUse = false,
)

fun worldClockEntity(): WorldClockEntity = WorldClockEntity(
    id = 3L,
    zoneId = "Europe/Berlin",
    label = "Home",
    sortOrder = 2,
)

fun lapEntity(): LapEntity = LapEntity(
    id = 9L,
    lapIndex = 3,
    splitMillis = 1_234L,
    cumulativeMillis = 5_678L,
)

// --- M3: zones, instants and alarm fixtures ---

/** Berlin 2026: spring forward 2026-03-29 02:00→03:00, fall back 2026-10-25 03:00→02:00. */
val BERLIN: ZoneId = ZoneId.of("Europe/Berlin")

/** New York 2026: spring forward 2026-03-08, fall back 2026-11-01. */
val NEW_YORK: ZoneId = ZoneId.of("America/New_York")

/** Lord Howe 2026: a **30-minute** gap on 2026-10-04 at 02:00. */
val LORD_HOWE: ZoneId = ZoneId.of("Australia/Lord_Howe")

/** Apia 2011: the calendar day 2011-12-30 never happened. */
val APIA: ZoneId = ZoneId.of("Pacific/Apia")

val UTC_ZONE: ZoneId = ZoneId.of("UTC")

/**
 * A local wall-clock reading resolved in [zone] the way `java.time` resolves
 * it. Use it for *inputs*; spell expectations with [offsetInstant] so an
 * assertion never restates the behaviour under test.
 */
fun instantAt(zone: ZoneId, iso: String): Instant =
    ZonedDateTime.of(LocalDateTime.parse(iso), zone).toInstant().toKotlinInstant()

/** An absolute instant, spelled with the offset it is expected to carry: `"2026-03-29T03:30+02:00"`. */
fun offsetInstant(iso: String): Instant = OffsetDateTime.parse(iso).toInstant().toKotlinInstant()

/** What [this] reads as on a wall clock in [zone]. */
fun Instant.localAt(zone: ZoneId): LocalDateTime =
    java.time.Instant.ofEpochMilli(toEpochMilliseconds()).atZone(zone).toLocalDateTime()

/** The offset [zone] was on at [this]. */
fun Instant.offsetAt(zone: ZoneId): java.time.ZoneOffset =
    java.time.Instant.ofEpochMilli(toEpochMilliseconds()).atZone(zone).offset

private fun java.time.Instant.toKotlinInstant(): Instant = Instant.fromEpochMilliseconds(toEpochMilli())

/** An alarm with only the fields M3 reasons about spelled out. */
fun alarmAt(
    id: Long = 1L,
    hour: Int,
    minute: Int = 0,
    repeatDays: RepeatDays = RepeatDays.NONE,
    enabled: Boolean = true,
    skipNextOccurrence: Boolean = false,
    snoozeMinutes: Int? = null,
    snoozeLimit: Int? = null,
    label: String = "Wake up",
    deleteAfterUse: Boolean = false,
): Alarm = Alarm(
    id = id,
    time = TimeOfDay(hour, minute),
    label = label,
    enabled = enabled,
    repeatDays = repeatDays,
    skipNextOccurrence = skipNextOccurrence,
    ringtoneUri = null,
    vibrate = null,
    snoozeMinutes = snoozeMinutes,
    snoozeLimit = snoozeLimit,
    volumeRampSeconds = null,
    dismissChallenge = null,
    createdAt = T0,
    updatedAt = T0,
    deleteAfterUse = deleteAfterUse,
)

/** Ring state, defaulted to the record an alarm with no stored row reads back as. */
fun ringState(
    alarmId: Long = 1L,
    snoozedUntil: Instant? = null,
    snoozeCount: Int = 0,
    ringingSince: Instant? = null,
    handledOccurrence: Instant? = null,
    skippedOccurrence: Instant? = null,
): AlarmRingState = AlarmRingState(
    alarmId = alarmId,
    snoozedUntil = snoozedUntil,
    snoozeCount = snoozeCount,
    ringingSince = ringingSince,
    handledOccurrence = handledOccurrence,
    skippedOccurrence = skippedOccurrence,
)

/**
 * One row of `AlarmEngine.upcoming()` as the list's pure builder sees it: the
 * alarm, what the resolver made of it, and where that came from.
 */
fun upcomingAlarm(
    id: Long = 1L,
    hour: Int = 7,
    minute: Int = 0,
    label: String = "Wake up",
    enabled: Boolean = true,
    repeatDays: RepeatDays = RepeatDays.NONE,
    skipNextOccurrence: Boolean = false,
    nextFire: Instant? = null,
    source: FireSource = FireSource.OCCURRENCE,
): UpcomingAlarm = UpcomingAlarm(
    alarm = alarmAt(
        id = id,
        hour = hour,
        minute = minute,
        repeatDays = repeatDays,
        enabled = enabled,
        skipNextOccurrence = skipNextOccurrence,
        label = label,
    ),
    nextFire = nextFire,
    source = source,
)

// --- M6: timer builders, beside `runningTimer()`'s every-field-distinct row ---

/**
 * One timer with only the fields M6 reasons about spelled out. The anchors are
 * passed, never derived, so a test can hand over the corrupt and stale
 * combinations a repository would never write.
 */
fun timerAt(
    id: Long = 1L,
    label: String = "Pasta",
    duration: Duration = 5.minutes,
    state: TimerState = TimerState.IDLE,
    remaining: Duration = duration,
    startedAtElapsedRealtime: Duration? = null,
    endsAtElapsedRealtime: Duration? = null,
    endsAtWallClock: Instant? = null,
    ringtoneUri: String? = null,
    sortOrder: Int = 0,
    deleteAfterUse: Boolean = false,
): Timer = Timer(
    id = id,
    label = label,
    duration = duration,
    state = state,
    remaining = remaining,
    startedAtElapsedRealtime = startedAtElapsedRealtime,
    endsAtElapsedRealtime = endsAtElapsedRealtime,
    endsAtWallClock = endsAtWallClock,
    ringtoneUri = ringtoneUri,
    sortOrder = sortOrder,
    createdAt = T0,
    updatedAt = T0,
    deleteAfterUse = deleteAfterUse,
)

fun idleTimer(
    id: Long = 1L,
    duration: Duration = 5.minutes,
    label: String = "Pasta",
    sortOrder: Int = 0,
    ringtoneUri: String? = null,
    deleteAfterUse: Boolean = false,
): Timer = timerAt(
    id = id,
    label = label,
    duration = duration,
    state = TimerState.IDLE,
    remaining = duration,
    sortOrder = sortOrder,
    ringtoneUri = ringtoneUri,
    deleteAfterUse = deleteAfterUse,
)

/** RUNNING with all three anchors derived from one reading of both clocks, [left] from now. */
fun runningTimerWith(
    id: Long = 1L,
    left: Duration,
    elapsedNow: Duration = Duration.ZERO,
    wallNow: Instant = T0,
    duration: Duration = 5.minutes,
    label: String = "Pasta",
    sortOrder: Int = 0,
    ringtoneUri: String? = null,
    deleteAfterUse: Boolean = false,
): Timer = timerAt(
    id = id,
    label = label,
    duration = duration,
    state = TimerState.RUNNING,
    remaining = left,
    startedAtElapsedRealtime = elapsedNow,
    endsAtElapsedRealtime = elapsedNow + left,
    endsAtWallClock = wallNow + left,
    sortOrder = sortOrder,
    ringtoneUri = ringtoneUri,
    deleteAfterUse = deleteAfterUse,
)

fun pausedTimer(
    id: Long = 1L,
    remaining: Duration = 1.minutes,
    duration: Duration = 5.minutes,
    label: String = "Pasta",
    sortOrder: Int = 0,
    ringtoneUri: String? = null,
): Timer = timerAt(
    id = id,
    label = label,
    duration = duration,
    state = TimerState.PAUSED,
    remaining = remaining,
    sortOrder = sortOrder,
    ringtoneUri = ringtoneUri,
)

fun expiredTimer(
    id: Long = 1L,
    duration: Duration = 5.minutes,
    label: String = "Pasta",
    sortOrder: Int = 0,
    ringtoneUri: String? = null,
    deleteAfterUse: Boolean = false,
): Timer = timerAt(
    id = id,
    label = label,
    duration = duration,
    state = TimerState.EXPIRED,
    remaining = Duration.ZERO,
    sortOrder = sortOrder,
    ringtoneUri = ringtoneUri,
    deleteAfterUse = deleteAfterUse,
)
