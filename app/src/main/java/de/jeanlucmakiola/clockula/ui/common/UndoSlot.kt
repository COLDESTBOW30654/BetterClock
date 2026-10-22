package de.jeanlucmakiola.clockula.ui.common

import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The one deletion an Undo snackbar can still bring back: offered by a delete,
 * claimed once by the snackbar's answer.
 *
 * Deliberately memory only: an Undo that survived process death would be
 * offered with no snackbar anyone remembers.
 */
open class UndoSlot<T : Any>(private val clock: ElapsedRealtimeClock) {

    private val slot = MutableStateFlow<T?>(null)

    @Volatile
    private var offeredAt: Duration = Duration.ZERO

    /** The offer a snackbar has already been put up for, which can no longer go stale. */
    @Volatile
    private var shown: T? = null

    /** Null when there is nothing to undo. */
    val pending: StateFlow<T?> = slot.asStateFlow()

    /** A newer deletion replaces an older one: only the latest snackbar is on screen. */
    fun offer(deleted: T) {
        offeredAt = clock.elapsedRealtime()
        shown = null
        slot.value = deleted
    }

    /**
     * Claims [deleted] for its one answer. False when it has already been
     * answered or replaced, so a second tap cannot restore it twice and a
     * stale snackbar cannot drop a newer deletion.
     */
    fun take(deleted: T): Boolean = slot.compareAndSet(deleted, null)

    /**
     * Whether [deleted] was offered too long ago to put a snackbar up for now.
     * A delete can land while no list is on screen to show it (the app sent
     * to the background the moment the editor's Delete was tapped); offered
     * hours later, its Undo would restore a snapshot out of any context. Never
     * true once [markShown].
     */
    fun isStale(deleted: T): Boolean =
        slot.value == deleted && shown != deleted && clock.elapsedRealtime() - offeredAt > SHOW_WITHIN

    /**
     * A snackbar is up for [deleted]. From now on only its answer settles it, so
     * a rotation after a long accessibility timeout still shows it again.
     */
    fun markShown(deleted: T) {
        if (slot.value == deleted) shown = deleted
    }

    private companion object {
        /** Comfortably longer than a rotation, far shorter than a forgotten app. */
        val SHOW_WITHIN: Duration = 30.seconds
    }
}
