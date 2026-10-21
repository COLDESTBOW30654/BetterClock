package de.jeanlucmakiola.clockula.ui.alarms

import de.jeanlucmakiola.clockula.domain.alarm.DeletedAlarm
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The one deleted alarm an Undo can still bring back.
 *
 * A singleton rather than ViewModel state, because the two places that delete
 * are not the place that offers the Undo. The editor is popped the moment its
 * alarm is gone, so its ViewModel is cleared before any snackbar could be
 * answered; the list underneath shows the snackbar instead, and reads the
 * deletion from here. Held until the snackbar is answered, times out or is
 * left unanswered ([de.jeanlucmakiola.clockula.ui.common.UndoSnackbarEffect]).
 *
 * Memory only, deliberately: an Undo that survived process death would be
 * offered with no snackbar anyone remembers.
 */
@Singleton
class AlarmUndo @Inject constructor() {

    private val slot = MutableStateFlow<DeletedAlarm?>(null)

    /** Null when there is nothing to undo. */
    val pending: StateFlow<DeletedAlarm?> = slot.asStateFlow()

    /** A newer deletion replaces an older one: only the latest snackbar is on screen. */
    fun offer(deleted: DeletedAlarm) {
        slot.value = deleted
    }

    /**
     * Claims [deleted] for its one answer. False when it has already been
     * answered or replaced, so a second tap cannot restore it twice and a
     * stale snackbar cannot drop a newer deletion.
     */
    fun take(deleted: DeletedAlarm): Boolean = slot.compareAndSet(deleted, null)
}
