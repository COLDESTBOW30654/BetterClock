package de.jeanlucmakiola.clockula.ui.alarms

import android.content.res.Resources
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.domain.alarm.AlarmSetCountdown
import de.jeanlucmakiola.clockula.domain.format.NextFireLabel
import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** "Alarm set for … from now", about one alarm, until a screen has shown it (#19). */
data class AlarmSetNotice(
    val alarmId: Long,
    val countdown: NextFireLabel,
    /** On the monotonic clock: a wall clock set back must not make an old notice fresh. */
    val announcedAt: Duration,
)

/**
 * Says how long until an alarm rings, right after a user action in the app set
 * it — the moment an AM/PM or wrong-day slip is cheapest to notice (#19).
 *
 * Only the list and the editor call it, so an alarm set through the
 * `AlarmClock` intents never announces itself: those already get the
 * status-bar icon.
 *
 * App-wide, and a **state** rather than an event: the notice stays until a
 * screen has shown it to the end ([consumed]). The usual way to set an alarm is
 * pick → OK → back, and back disposes the editor's snackbar a moment after it
 * appeared; the list underneath picks the same notice up. Announcing runs on
 * the application scope for the same reason — leaving the editor while its
 * repeat days settle must not lose them.
 */
@Singleton
internal class AlarmSetAnnouncer @Inject constructor(
    private val engine: AlarmEngine,
    private val wall: WallClock,
    private val elapsed: ElapsedRealtimeClock,
    // `@param:` — the qualifier has no explicit @Target, and K2 resolves a bare
    // annotation on a constructor `val` to the property instead.
    @param:ApplicationScope private val appScope: CoroutineScope,
) {
    private val current = MutableStateFlow<AlarmSetNotice?>(null)

    /**
     * Serialises the read-then-publish: two switch taps in quick succession
     * must not let the earlier read land last — "set for 9 hours" about an
     * alarm that is off.
     */
    private val lock = Mutex()

    /** The request still settling, and the alarm it is about. Guarded by `this`. */
    private var pending: Job? = null
    private var pendingFor: Long? = null

    /**
     * The notice to show, or null. Past [FRESH_FOR] it is dropped unshown: a
     * countdown that surfaced when the user came back to the app a while later
     * would be wrong, and about something they did long ago.
     */
    val notice: Flow<AlarmSetNotice?> = current.map { notice ->
        notice?.takeIf { elapsed.elapsedRealtime() - it.announcedAt < FRESH_FOR }
    }

    /**
     * Call once the write is stored. Announces [alarmId] after [settle], unless
     * a newer request replaces this one first — latest wins, so a burst of
     * changes is one snackbar. It reads the alarm as it is then, so it is never
     * about a superseded value; an alarm that will not ring takes back a notice
     * still standing about it, and otherwise says nothing.
     */
    fun announce(alarmId: Long, settle: Duration = Duration.ZERO) {
        synchronized(this) {
            pending?.cancel()
            pendingFor = alarmId
            pending = appScope.launch {
                delay(settle)
                publish(alarmId)
            }
        }
    }

    /** Takes back anything said or about to be said about [alarmId]: it was deleted or dismissed. */
    fun retract(alarmId: Long) {
        synchronized(this) {
            if (pendingFor == alarmId) {
                pending?.cancel()
                pending = null
                pendingFor = null
            }
        }
        current.update { notice -> notice?.takeUnless { it.alarmId == alarmId } }
    }

    /** [notice] was shown until it timed out or was swiped away. */
    fun consumed(notice: AlarmSetNotice) {
        current.compareAndSet(notice, null)
    }

    private suspend fun publish(alarmId: Long) = lock.withLock {
        // One `now` for both ends of the countdown, or a resolve that lands a
        // hair past the occurrence would read as a day and an hour.
        val now = wall.now()
        val countdown = AlarmSetCountdown.of(engine.upcomingFor(alarmId, now), now)
        current.update { standing ->
            when {
                // The same words about the same alarm stay as they are, rather
                // than taking the snackbar down and putting it straight back.
                countdown != null && standing?.alarmId == alarmId && standing.countdown == countdown -> standing
                countdown != null -> AlarmSetNotice(alarmId, countdown, elapsed.elapsedRealtime())
                standing?.alarmId == alarmId -> null
                else -> standing
            }
        }
    }

    private companion object {
        /** Comfortably longer than a short snackbar, so a hand-over between screens fits. */
        val FRESH_FOR = 10.seconds
    }
}

/**
 * Shows [notice] on [host] while the screen is resumed. Latest wins: a new
 * countdown replaces the one on screen rather than queueing behind it, and a
 * null takes it down.
 *
 * Resumed, not merely composed: during a navigation cross-fade only the screen
 * arriving is resumed, so the two never show it at once, and in the background
 * nobody would see it. [onShown] runs only when the snackbar ended on its own or
 * was swiped away; one cut short — by leaving, a rotation, the app going to the
 * background — stays pending for whichever screen resumes next.
 */
@Composable
internal fun AlarmSetSnackbarEffect(
    notice: Flow<AlarmSetNotice?>,
    host: SnackbarHostState,
    onShown: (AlarmSetNotice) -> Unit,
) {
    val resources = LocalResources.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val shown by rememberUpdatedState(onShown)
    LaunchedEffect(notice, host, resources, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            notice.collectLatest { current ->
                if (current == null) return@collectLatest
                host.showSnackbar(alarmSetMessage(resources, current.countdown) ?: return@collectLatest)
                shown(current)
            }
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
