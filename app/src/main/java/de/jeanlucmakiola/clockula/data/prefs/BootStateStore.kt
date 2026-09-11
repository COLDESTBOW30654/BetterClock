package de.jeanlucmakiola.clockula.data.prefs

import de.jeanlucmakiola.clockula.domain.time.BootId
import de.jeanlucmakiola.floret.prefs.PrefStore
import javax.inject.Inject
import javax.inject.Singleton

/** The DataStore half of the boot gate. Nothing else touches [SystemPrefs]. */
@Singleton
open class BootStateStore @Inject constructor(private val store: PrefStore) {

    /** Null when there is no known previous boot — i.e. "repair". */
    open suspend fun lastBootId(): BootId? = BootId.decode(store.get(SystemPrefs.lastBootId))

    open suspend fun setLastBootId(id: BootId) = store.set(SystemPrefs.lastBootId, id.encode())
}
