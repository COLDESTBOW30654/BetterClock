package de.jeanlucmakiola.clockula.ui.screensaver

import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverDrift
import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverSettings
import de.jeanlucmakiola.clockula.domain.time.ClockChanges
import de.jeanlucmakiola.clockula.domain.time.HourFormat
import de.jeanlucmakiola.clockula.domain.time.MinuteBoundary
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import de.jeanlucmakiola.clockula.domain.widget.NextAlarmWidgetModel
import de.jeanlucmakiola.clockula.domain.widget.NextAlarmWidgetPresenter
import de.jeanlucmakiola.floret.prefs.Appearance
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.toJavaInstant

/** One frame of the screen saver: everything it draws, resolved to the minute. */
internal data class ScreenSaverUiState(
    val settings: ScreenSaverSettings,
    /** The device's local time, truncated to the minute. */
    val time: LocalDateTime,
    val use24Hour: Boolean,
    val nextAlarm: NextAlarmWidgetModel,
    val position: ScreenSaverDrift.Position,
)

/**
 * Prefs + the alarm engine + the clocks → the screen saver's state, for both
 * of its hosts: the system's `ClockulaDreamService` and the app's own
 * `ScreenSaverActivity`.
 *
 * It wakes **once a minute**, on the minute ([MinuteBoundary]) — the face
 * shows no seconds, so a sub-second ticker would only burn battery on a
 * screen left up all night — and at once when the device's clock is changed
 * ([ClockChanges]: the time, the zone, or 12/24-hour). The next alarm is the
 * next-alarm widget's own model ([NextAlarmWidgetPresenter]), re-resolved on
 * every wake so an alarm that just rang moves on to its next occurrence.
 */
@Singleton
internal class ScreenSaverSource @Inject constructor(
    private val settings: SettingsPrefs,
    private val alarmEngine: AlarmEngine,
    private val wallClock: WallClock,
    private val zones: ZoneProvider,
    private val clockChanges: ClockChanges,
    private val hourFormat: HourFormat,
) {

    val appearance: Flow<Appearance> = settings.appearance

    fun state(): Flow<ScreenSaverUiState> =
        combine(settings.screenSaver, alarmEngine.upcoming(minuteTicks())) { screenSaver, upcoming ->
            val now = wallClock.now()
            val zone = zones.current()
            ScreenSaverUiState(
                settings = screenSaver,
                time = ZonedDateTime.ofInstant(now.toJavaInstant(), zone)
                    .toLocalDateTime()
                    .truncatedTo(ChronoUnit.MINUTES),
                use24Hour = hourFormat.is24Hour(),
                nextAlarm = NextAlarmWidgetPresenter.present(upcoming, now, zone),
                position = ScreenSaverDrift.positionAt(now),
            )
        }.distinctUntilChanged()

    /**
     * Emits at once, then at every minute boundary. A clock change restarts
     * the wait, since a `delay` measured against the old time would land on
     * the wrong boundary.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun minuteTicks(): Flow<Unit> = clockChanges.changes()
        .onStart { emit(Unit) }
        .flatMapLatest {
            flow {
                while (true) {
                    emit(Unit)
                    delay(MinuteBoundary.untilNext(wallClock.now()))
                }
            }
        }
}
