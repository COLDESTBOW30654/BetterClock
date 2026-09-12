package de.jeanlucmakiola.clockula.data.timers

import de.jeanlucmakiola.clockula.data.prefs.TimerPrefs
import de.jeanlucmakiola.floret.prefs.PrefStore
import kotlinx.coroutines.flow.Flow
import kotlin.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The DataStore half of the timer ring: one nullable wall-clock instant saying
 * when the current session began *sounding*. Null means no session. A single
 * record, so docs/PLAN.md §5 sends it here rather than to a Room table — and
 * volatile ring state then stays out of M10's backup of a timer (D14).
 */
@Singleton
class TimerRingStateStore @Inject constructor(private val store: PrefStore) {

    /** Built once, distinct-until-changed (ARCHITECTURE.md §6). */
    val soundingSince: Flow<Instant?> = store.flow(TimerPrefs.ringSoundingSince)

    suspend fun current(): Instant? = store.get(TimerPrefs.ringSoundingSince)

    suspend fun set(instant: Instant?) = store.set(TimerPrefs.ringSoundingSince, instant)
}
