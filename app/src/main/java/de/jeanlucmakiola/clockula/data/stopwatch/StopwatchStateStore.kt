package de.jeanlucmakiola.clockula.data.stopwatch

import de.jeanlucmakiola.clockula.data.prefs.StopwatchPrefs
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.floret.prefs.PrefStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** The DataStore half of the stopwatch. Nothing else touches [StopwatchPrefs]. */
@Singleton
class StopwatchStateStore @Inject constructor(private val store: PrefStore) {

    /**
     * Distinct-until-changed; built once, so a collector does not restart it.
     * Read from one snapshot rather than composed from four key flows, so an
     * emission is always a whole record.
     */
    val run: Flow<StopwatchRun> = store.data.map(StopwatchPrefs::read).distinctUntilChanged()

    suspend fun current(): StopwatchRun = run.first()

    /** One transaction for all four keys: a torn record is never persisted or observed. */
    suspend fun set(run: StopwatchRun) = store.edit { StopwatchPrefs.write(it, run) }
}
