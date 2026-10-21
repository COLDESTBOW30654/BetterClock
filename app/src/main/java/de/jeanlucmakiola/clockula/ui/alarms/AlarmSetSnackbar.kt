package de.jeanlucmakiola.clockula.ui.alarms

import android.content.res.Resources
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalResources
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.domain.alarm.AlarmSetCountdown
import de.jeanlucmakiola.clockula.domain.format.NextFireLabel
import de.jeanlucmakiola.clockula.domain.time.WallClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** "Alarm set for … from now", about one alarm, until a screen has shown it (#19). */
data class AlarmSetNotice(
    val alarmId: Long,
    val countdown: NextFireLabel,
    val announcedAt: Instant,
)

/**
 * Says how long until an alarm rings, right after a user action in the app set
 * it — the moment an AM/PM or wrong-day slip is cheapest to notice (#19).
 *
 * Only the list and the editor call it, so an alarm set through the
 * `AlarmClock` intents never announces itself: those already get the
 * status-bar icon.
 *
 * A **state**, held app-wide, not an event: the notice stays until a screen
 * has shown it to the end ([consumed]). The usual way to set an alarm is
 * pick → OK → back, and back disposes the editor's snackbar a moment after it
 * appeared; a one-shot event would be gone with it, while this one is picked
 * up again by the list underneath. A rotation mid-snackbar re-shows it the
 * same way.
 */
@Singleton
internal class AlarmSetAnnouncer @Inject constructor(
    private val engine: AlarmEngine,
    private val wall: WallClock,
) {
    private val current = MutableStateFlow<AlarmSetNotice?>(null)

    /**
     * Serialises [announce]: it reads storage and suspends before it writes
     * [current], and two switch taps in quick succession must not let the
     * earlier read land last — "set for 9 hours" about an alarm that is off.
     */
    private val lock = Mutex()

    /**
     * The notice to show, or null. Past [FRESH_FOR] it is dropped unshown: a
     * countdown that surfaced when the user came back to the app an hour
     * later would be wrong, and about something they did long ago.
     */
    val notice: Flow<AlarmSetNotice?> = current.map { notice ->
        notice?.takeIf { wall.now() - it.announcedAt < FRESH_FOR }
    }

    /**
     * Call once the write is stored. Reads the alarm as it is now, so it is never
     * about a superseded value. An alarm that will not ring takes back a notice
     * still pending about it, and otherwise says nothing.
     */
    suspend fun announce(alarmId: Long): Unit = lock.withLock {
        val now = wall.now()
        val countdown = AlarmSetCountdown.of(engine.upcomingFor(alarmId), now)
        if (countdown != null) {
            current.value = AlarmSetNotice(alarmId, countdown, announcedAt = now)
        } else if (current.value?.alarmId == alarmId) {
            current.value = null
        }
    }

    /** [notice] was shown until it timed out or was swiped away. */
    fun consumed(notice: AlarmSetNotice) {
        current.compareAndSet(notice, null)
    }

    private companion object {
        /** Comfortably longer than a short snackbar, so a hand-over between screens fits. */
        val FRESH_FOR = 10.seconds
    }
}

/**
 * Shows [notice] on [host]. Latest wins: a new countdown replaces the one on
 * screen rather than queueing behind it, so a burst of changes is one snackbar
 * that ends up saying the right thing, and a null takes it down.
 *
 * [onShown] runs only when the snackbar ended on its own or was swiped away.
 * One cut short — by leaving the screen, or a rotation — stays pending for the
 * next screen to show.
 */
@Composable
internal fun AlarmSetSnackbarEffect(
    notice: Flow<AlarmSetNotice?>,
    host: SnackbarHostState,
    onShown: (AlarmSetNotice) -> Unit,
) {
    val resources = LocalResources.current
    val shown by rememberUpdatedState(onShown)
    LaunchedEffect(notice, host, resources) {
        notice.collectLatest { current ->
            if (current == null) return@collectLatest
            val message = alarmSetMessage(resources, current.countdown)
            if (message != null) host.showSnackbar(message)
            shown(current)
        }
    }
}

/**
 * The full sentence: proper plurals, and the unit pairs the row's countdown
 * uses — minutes, hours and minutes, or days and hours. A zero second unit is
 * left out, as the row leaves it out: "7 hours", not "7 hours and 0 minutes".
 */
internal fun alarmSetMessage(resources: Resources, countdown: NextFireLabel): String? {
    fun days(n: Int) = resources.getQuantityString(R.plurals.alarm_set_days, n, n)
    fun hours(n: Int) = resources.getQuantityString(R.plurals.alarm_set_hours, n, n)
    fun minutes(n: Int) = resources.getQuantityString(R.plurals.alarm_set_minutes, n, n)
    fun pair(first: String, second: String?) =
        if (second == null) first else resources.getString(R.string.alarm_set_units_pair, first, second)

    val span = when (countdown) {
        NextFireLabel.NotScheduled -> return null
        NextFireLabel.Imminent -> return resources.getString(R.string.alarm_set_imminent)
        is NextFireLabel.InMinutes -> minutes(countdown.minutes)
        is NextFireLabel.InHoursMinutes ->
            pair(hours(countdown.hours), countdown.minutes.takeIf { it > 0 }?.let(::minutes))
        is NextFireLabel.InDaysHours ->
            pair(days(countdown.days), countdown.hours.takeIf { it > 0 }?.let(::hours))
    }
    return resources.getString(R.string.alarm_set_for, span)
}
