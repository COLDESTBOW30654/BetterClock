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
