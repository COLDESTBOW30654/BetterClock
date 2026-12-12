package de.jeanlucmakiola.clockula.data.timers

import de.jeanlucmakiola.clockula.data.prefs.TimerPrefs
import de.jeanlucmakiola.floret.prefs.PrefStore
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Which transient timer the quick-timer Quick Settings tile last started
 * (#26) — the tile's counterpart of the quick-timer widget's per-instance
 * Glance state. One volatile record, so DataStore rather than Room, and out
 * of the backup for the reason [TimerRingStateStore] gives.
 */
@Singleton
class QuickTileStateStore @Inject constructor(private val store: PrefStore) {

    /** Built once, distinct-until-changed (ARCHITECTURE.md §6). */
    val timerId: Flow<Long?> = store.flow(TimerPrefs.quickTileTimerId)

    suspend fun currentTimerId(): Long? = store.get(TimerPrefs.quickTileTimerId)

    suspend fun setTimerId(id: Long?) = store.set(TimerPrefs.quickTileTimerId, id)
}
