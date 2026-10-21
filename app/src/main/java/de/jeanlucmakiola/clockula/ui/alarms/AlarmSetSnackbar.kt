package de.jeanlucmakiola.clockula.ui.alarms

import android.content.res.Resources
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalResources
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.domain.alarm.AlarmSetCountdown
import de.jeanlucmakiola.clockula.domain.format.NextFireLabel
import de.jeanlucmakiola.clockula.domain.time.WallClock
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest

/** A one-shot for the alarm screens' "Alarm set for … from now" snackbar (#19). */
sealed interface AlarmSetSnackbar {
    data class Show(val countdown: NextFireLabel) : AlarmSetSnackbar

    /** Takes back a "set for" that stopped being true: the alarm was switched off. */
    data object Hide : AlarmSetSnackbar
}

/**
 * Says how long until an alarm rings, right after a user action in the app set
 * it — the moment an AM/PM or wrong-day slip is cheapest to notice (#19).
 *
 * Only the list and the editor own one, so an alarm set through the
 * `AlarmClock` intents never announces itself: those already get the
 * status-bar icon. Not thread-safe; both owners call it from `viewModelScope`.
 */
internal class AlarmSetAnnouncer(
    private val engine: AlarmEngine,
    private val wall: WallClock,
) {
    // Dropped, not buffered, with nobody collecting: a countdown that surfaced
    // minutes later, when the screen came back, would be stale — and about an
    // action the user has long since moved on from.
    private val pending = MutableSharedFlow<AlarmSetSnackbar>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    val snackbars: Flow<AlarmSetSnackbar> = pending.asSharedFlow()

    /** The alarm the last [AlarmSetSnackbar.Show] was about, so only it can be taken back. */
    private var announced: Long? = null

    /** Call once the write is stored. Says nothing for an alarm that will not ring. */
    suspend fun announce(alarmId: Long) {
        val countdown = AlarmSetCountdown.of(engine.upcomingFor(alarmId), wall.now())
        when {
            countdown != null -> {
                announced = alarmId
                pending.tryEmit(AlarmSetSnackbar.Show(countdown))
            }
            announced == alarmId -> {
                announced = null
                pending.tryEmit(AlarmSetSnackbar.Hide)
            }
        }
    }
}

/**
 * Shows [snackbars] on [host]. Latest wins: a new countdown replaces the one on
 * screen rather than queueing behind it, so a burst of changes is one snackbar
 * that ends up saying the right thing.
 */
@Composable
internal fun AlarmSetSnackbarEffect(snackbars: Flow<AlarmSetSnackbar>, host: SnackbarHostState) {
    val resources = LocalResources.current
    LaunchedEffect(snackbars, host, resources) {
        snackbars.collectLatest { snackbar ->
            when (snackbar) {
                is AlarmSetSnackbar.Show ->
                    alarmSetMessage(resources, snackbar.countdown)?.let { host.showSnackbar(it) }
                // The previous Show was cancelled by collectLatest, which already
                // dismissed it; this covers one shown before a recomposition.
                AlarmSetSnackbar.Hide -> host.currentSnackbarData?.dismiss()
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
