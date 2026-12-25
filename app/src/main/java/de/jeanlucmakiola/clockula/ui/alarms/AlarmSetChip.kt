package de.jeanlucmakiola.clockula.ui.alarms

import android.content.res.Resources
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.kyant.shapes.Capsule
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.domain.alarm.AlarmSetCountdown
import de.jeanlucmakiola.clockula.domain.format.NextFireLabel
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.components.SnackChip
import de.jeanlucmakiola.floret.components.SnackChipHeight
import de.jeanlucmakiola.floret.components.SnackChipMargin
import de.jeanlucmakiola.floret.di.ApplicationScope
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme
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

/** "Alarm in …", about one alarm, as a screen should show it (#19). */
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
 * alarm is pick → OK → back, and back disposes the editor's chip a moment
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
                // restart a chip already showing. They can only take it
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
     * the chip names no alarm, so a settling announcement about one must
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

    /** [notice] was shown until it timed out. */
    fun consumed(notice: AlarmSetNotice) = clear(notice.sequence)

    private fun clear(sequence: Long) {
        current.update { standing -> standing?.takeUnless { it.sequence == sequence } }
    }

    private companion object {
        /** Comfortably longer than the chip stands, so a hand-over between screens fits. */
        val FRESH_FOR = 10.seconds
    }
}

/**
 * Shows [notice] as the family's [SnackChip] while the screen is resumed, in a
 * FAB-height band along the bottom edge. Latest wins: a new countdown replaces
 * the one on screen rather than queueing behind it, and a null takes it down.
 *
 * Resumed, not merely composed: during a navigation cross-fade only the screen
 * arriving is resumed, so the two never show it at once, and in the background
 * nobody would see it. [onShown] runs only when the chip stood for its full
 * time; one cut short — by leaving, a rotation, the app going to the
 * background — stays pending for whichever screen resumes next.
 *
 * The chip carries no timer of its own, so the stand is a short snackbar's,
 * stretched the way the accessibility settings ask.
 *
 * [endClearance] is what the band keeps free at its end for a FAB sharing it;
 * the message ellipsises short of it instead of running underneath.
 */
@Composable
internal fun AlarmSetChipBand(
    notice: Flow<AlarmSetNotice?>,
    onShown: (AlarmSetNotice) -> Unit,
    modifier: Modifier = Modifier,
    endClearance: Dp = 0.dp,
) {
    val resources = LocalResources.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val accessibility = LocalAccessibilityManager.current
    val shown by rememberUpdatedState(onShown)
    // Kept after the chip hides, so its exit animation still has words in it.
    var message by remember { mutableStateOf<String?>(null) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(notice, resources, lifecycle, accessibility) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            notice.collectLatest { current ->
                if (current == null) return@collectLatest
                // A notice with nothing to say is used up all the same, so it
                // cannot sit pending for ever.
                alarmSetMessage(resources, current.countdown)?.let { text ->
                    message = text
                    visible = true
                    try {
                        delay(
                            accessibility?.calculateRecommendedTimeoutMillis(
                                SHOWN_FOR_MILLIS,
                                containsIcons = false,
                                containsText = true,
                                containsControls = false,
                            ) ?: SHOWN_FOR_MILLIS,
                        )
                    } finally {
                        visible = false
                    }
                }
                shown(current)
            }
        }
    }
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = SnackChipMargin, end = SnackChipMargin, bottom = SnackChipMargin)
            .height(SnackChipHeight),
        contentAlignment = Alignment.CenterStart,
    ) {
        message?.let { text ->
            if (isMiuix) {
                val shape = Capsule()
                AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = (maxWidth - endClearance).coerceAtLeast(0.dp))
                            .clip(shape)
                            .background(MiuixTheme.colorScheme.surfaceContainerHighest, shape)
                            .border(
                                width = 0.75.dp,
                                color = MiuixTheme.colorScheme.outline.copy(alpha = 0.14f),
                                shape = shape,
                            )
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        MiuixText(
                            text = text,
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                // The band's full height, as a chip with an Undo stands in the
                // other apps; on the secondary container, so it reads apart from
                // the alarm cards behind it.
                SnackChip(
                    visible = visible,
                    message = text,
                    modifier = Modifier.fillMaxHeight(),
                    maxWidth = maxWidth - endClearance,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                )
            }
        }
    }
}

/** A short snackbar's stand. */
private const val SHOWN_FOR_MILLIS = 4_000L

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
