package de.jeanlucmakiola.clockula.ui.alarms

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.data.alarms.AlarmRepository
import de.jeanlucmakiola.clockula.domain.AlarmDefaults
import de.jeanlucmakiola.clockula.domain.AlarmDraft
import de.jeanlucmakiola.clockula.domain.alarm.DeletedAlarm
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The alarm list: what it shows, the "+" that creates a row, the row's switch and swipe, and the Undo. */
@HiltViewModel
class AlarmsViewModel @Inject internal constructor(
    private val alarms: AlarmRepository,
    private val engine: AlarmEngine,
    private val wall: WallClock,
    private val zones: ZoneProvider,
    private val source: AlarmListSource,
    private val undo: AlarmUndo,
    // `@param:` — see AlarmEditorViewModel.
    @param:ApplicationScope private val appScope: CoroutineScope,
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

    /** The deletion the list's snackbar offers to undo, from the swipe or the editor. Null when none. */
    val pendingUndo: StateFlow<DeletedAlarm?> = undo.pending

    /**
     * The swipe's delete. No confirmation: the snackbar's Undo is the safety
     * net, and it catches the same slip a dialog would without taxing every
     * delete the user meant.
     */
    fun onDelete(alarmId: Long) {
        // Never a ringing alarm: the card leads to its ring screen then, and the
        // engine re-checks under its lock in case the ring began mid-swipe.
        // On the application scope: the card has already been thrown away, so
        // a back press while the engine lock is busy must not drop the delete.
        appScope.launch { engine.delete(alarmId, unlessRinging = true)?.let(undo::offer) }
    }

    /**
     * The snackbar's Undo. Claimed first, so a double tap restores once, and
     * restored on the application scope: once claimed there is no second
     * chance, so a back press that clears this ViewModel must not drop it.
     */
    fun onUndoDelete(deleted: DeletedAlarm) {
        if (!undo.take(deleted)) return
        appScope.launch { engine.restore(deleted) }
    }

    /** The snackbar timed out or was swiped away: the delete stands. */
    fun onUndoExpired(deleted: DeletedAlarm) {
        undo.take(deleted)
    }

    /** Offered too long ago to show a snackbar for now ([AlarmUndo.isStale]). */
    fun isUndoStale(deleted: DeletedAlarm): Boolean = undo.isStale(deleted)

    /** The snackbar is up; only its answer settles the deletion now. */
    fun onUndoShown(deleted: DeletedAlarm) = undo.markShown(deleted)

    /** Dismisses a ring first when switching off (M5 D11), then re-resolves. */
    fun onToggleEnabled(alarmId: Long, enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled) stopRingIfRinging(alarmId)
            alarms.setEnabled(alarmId, enabled)
            engine.reschedule()
        }
    }

    /**
     * The ring service is a single global slot the resolver cannot reach, and
     * its auto-silence backstop disarms itself once `ringingSince` is null — so
     * switching off a *ringing* alarm has to go through the engine first, or it
     * sounds until the wake lock expires. Conditional, because dismissing a
     * merely snoozed alarm would drop a snooze it should keep (M5 D11).
     */
    private suspend fun stopRingIfRinging(alarmId: Long) {
        if (engine.ringSession()?.alarm?.id == alarmId) engine.dismiss(alarmId)
    }
}

/** The window a rotation has to re-subscribe in before the ticker is dropped. */
private const val SUBSCRIPTION_GRACE_MS = 5_000L
