package de.jeanlucmakiola.clockula.ui.alarms

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.data.alarms.AlarmRepository
import de.jeanlucmakiola.clockula.domain.AlarmDefaults
import de.jeanlucmakiola.clockula.domain.AlarmDraft
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Instant
import javax.inject.Inject

/** The alarm list: what it shows, the "+" that creates a row, and the row's switch. */
@HiltViewModel
class AlarmsViewModel @Inject internal constructor(
    private val alarms: AlarmRepository,
    private val engine: AlarmEngine,
    private val wall: WallClock,
    private val zones: ZoneProvider,
    private val source: AlarmListSource,
) : ViewModel() {

    val state: StateFlow<AlarmsUiState> = source.rows()
        .map<List<AlarmRowState>, AlarmsUiState>(AlarmsUiState::Loaded)
        // `WhileSubscribed`, not `Eagerly`: the upstream is a 30-second ticker
        // plus a full resolver pass over every alarm, and eager sharing kept it
        // waking with nobody looking — the editor on top, or the app in the
        // background. The timeout is what gives rotation the same resilience
        // eager sharing did.
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS), AlarmsUiState.Loading)

    // A one-shot, and *conflated*: an id that has already been navigated to must
    // not be replayed on the next collection, and two ids must never stack up
    // into two navigations (M5 D22).
    private val newAlarms = Channel<Long>(Channel.CONFLATED)

    /** One-shot: the id of a freshly created alarm, for the caller to navigate to. */
    val openEditor: Flow<Long> = newAlarms.receiveAsFlow().onEach { creating = false }

    /**
     * True from the tap until the id has been handed over. A double-tapped FAB
     * would otherwise create **two** alarms and push two editors onto the stack,
     * leaving the user on the second one with the first behind back.
     */
    private var creating: Boolean = false

    /** Creates an enabled one-shot alarm at the next whole hour, then emits its id. */
    fun onAddAlarm() {
        if (creating) return
        creating = true
        viewModelScope.launch {
            val time = AlarmDefaults.nextWholeHour(wall.now(), zones.current())
            val id = alarms.create(AlarmDraft(time = time))
            // Created enabled, so it schedules at once — which is what tapping
            // "+" asked for (M5 D22).
            engine.reschedule()
            newAlarms.send(id)
        }
    }

    /** The `AlarmClock` contract's dismissal, and the chooser dialog's, through the engine (M9 D14). */
    fun onDismissUpcoming(alarmId: Long) {
        // One engine verb, so the contract's dismissal and the user's are the
        // same code: it closes a ring, arms a repeating alarm's skip, or
        // disables a one-shot — each of which moves state only the engine owns.
        viewModelScope.launch { engine.dismissUpcoming(alarmId) }
    }

    /**
     * The row's Dismiss chip (#16): the upcoming notification's own verb, so
     * a chip tapped as the alarm starts ringing dismisses nothing rather than
     * getting round the ring screen's challenge.
     */
    fun onDismissComing(alarmId: Long, fireAt: Instant) {
        viewModelScope.launch { engine.dismissUpcomingOccurrence(alarmId, fireAt) }
    }

    /** Dismisses a ring first when switching off (M5 D11), then re-resolves. */
    fun onToggleEnabled(alarmId: Long, enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled) stopRingIfRinging(alarmId)
            alarms.setEnabled(alarmId, enabled)
            engine.reschedule()
        }
    }

    /**
     * Switching off a *ringing* alarm goes through the engine first, so the ring
     * closes as a dismissal: the snooze notification cleared and the cycle
     * closed under the engine's lock. (Since #17 the engine would also stop the
     * sound when the next resolution sees the alarm disabled, but that is a
     * backstop, not the path.) Conditional, because dismissing a merely
     * snoozed alarm would drop a snooze it should keep (M5 D11).
     */
    private suspend fun stopRingIfRinging(alarmId: Long) {
        if (engine.ringSession()?.alarm?.id == alarmId) engine.dismiss(alarmId)
    }
}

/** The window a rotation has to re-subscribe in before the ticker is dropped. */
private const val SUBSCRIPTION_GRACE_MS = 5_000L
