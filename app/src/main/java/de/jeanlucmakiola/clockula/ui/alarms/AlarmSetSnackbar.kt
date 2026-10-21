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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** "Alarm set for … from now", about one alarm, as a screen should show it (#19). */
data class AlarmSetNotice(
    val alarmId: Long,
    val countdown: NextFireLabel,
    /** Which announcement this is, so [AlarmSetAnnouncer.consumed] takes back only that one. */
    val sequence: Long,
)

/**
 * Says how long until an alarm rings, right after a user action in the app set
 * it — the moment an AM/PM or wrong-day slip is cheapest to notice (#19).
 *
 * Only the list and the editor call it, so an alarm set through the
 * `AlarmClock` intents never announces itself: those already get the
 * status-bar icon.
 *
 * It records only *which* alarm was set, and when. What to say is derived from
 * the engine while a screen shows it, so it is never a stale or superseded
 * value, and an alarm switched off or deleted by any path — the row's switch,
 * the ring screen, a notification, an intent, a restore — says nothing.
 *
 * App-wide, and a **state** rather than an event: the announcement stands
 * until a screen has shown it to the end ([consumed]). The usual way to set an
 * alarm is pick → OK → back, and back disposes the editor's snackbar a moment
 * after it appeared; the list underneath picks the same announcement up. The
 * settle runs on the application scope for the same reason — leaving the
 * editor while its repeat days settle must not lose them.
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
    /** One user action's announcement. [at] is monotonic: a wall clock set back must not refresh it. */
    private data class Announcement(val alarmId: Long, val at: Duration, val sequence: Long)

    private val current = MutableStateFlow<Announcement?>(null)

    /** The request still settling, and the alarm it is about. Guarded by `this`. */
    private var pending: Job? = null
    private var pendingFor: Long? = null
    private var sequence = 0L

    /**
     * The notice to show, or null.
     *
     * Freshness is judged once, when a screen picks the announcement up: past
     * [FRESH_FOR] it is dropped unshown — a countdown surfacing when the user
     * came back to the app a while later would be about something they did
     * long ago — but one already showing is not cut off half-way. The engine
     * is observed only while an announcement stands, and a new announcement
     * re-subscribes, so its first read is from after the write that asked.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val notice: Flow<AlarmSetNotice?> = current
        .flatMapLatest { announcement ->
            if (announcement == null || elapsed.elapsedRealtime() - announcement.at >= FRESH_FOR) {
                flowOf(null)
            } else {
                // Worded once, from the first read: later writes — the next
                // repeat-day tap, a label keystroke across a minute — must not
                // restart a snackbar already showing. They can only take it
                // down, when the alarm stops ringing at all.
                var worded: AlarmSetNotice? = null
                engine.upcoming().map { upcoming ->
                    val entry = upcoming.firstOrNull { it.alarm.id == announcement.alarmId }
                    val countdown = AlarmSetCountdown.of(entry, wall.now())
                    if (countdown == null) {
                        // Nothing to say is the answer for good: left standing,
                        // it would speak up long after the action, should
                        // something else switch the alarm back on.
                        clear(announcement.sequence)
                        null
                    } else {
                        worded ?: AlarmSetNotice(announcement.alarmId, countdown, announcement.sequence)
                            .also { worded = it }
                    }
                }
            }
        }
        .distinctUntilChanged()

    /**
     * Call once the write is stored. Announces [alarmId] after [settle], unless
     * a newer request replaces this one first. Latest wins, across alarms too:
     * the snackbar names no alarm, so a settling announcement about one must
     * never land on top of the user's newer action on another and read as
     * that one's countdown.
     */
    fun announce(alarmId: Long, settle: Duration = Duration.ZERO) {
        synchronized(this) {
            pending?.cancel()
            pendingFor = alarmId
            pending = appScope.launch {
                delay(settle)
                synchronized(this@AlarmSetAnnouncer) {
                    // A retract or a newer request may have cancelled this one
                    // after its delay, while it waited for the monitor.
                    if (isActive) current.value = Announcement(alarmId, elapsed.elapsedRealtime(), ++sequence)
                }
            }
        }
    }

    /**
     * Takes back anything said or about to be said about [alarmId]. For a
     * change of state the engine would read as "still rings" — a dismissal
     * that skips the occurrence being counted down to.
     */
    fun retract(alarmId: Long) {
        synchronized(this) {
            if (pendingFor == alarmId) {
                pending?.cancel()
                pendingFor = null
            }
            current.update { standing -> standing?.takeUnless { it.alarmId == alarmId } }
        }
    }

    /** [notice] was shown until it timed out or was swiped away. */
    fun consumed(notice: AlarmSetNotice) = clear(notice.sequence)

    private fun clear(sequence: Long) {
        current.update { standing -> standing?.takeUnless { it.sequence == sequence } }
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
                // A notice with nothing to say is used up all the same, so it
                // cannot sit pending for ever.
                alarmSetMessage(resources, current.countdown)?.let { host.showSnackbar(it) }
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
