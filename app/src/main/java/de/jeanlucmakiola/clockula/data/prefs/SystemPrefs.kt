package de.jeanlucmakiola.clockula.data.prefs

import de.jeanlucmakiola.floret.prefs.Pref
import de.jeanlucmakiola.floret.prefs.nullableStringPref

/**
 * System-level facts the app remembers across processes. Only [BootStateStore]
 * touches these keys.
 */
object SystemPrefs {
    /** The encoded [de.jeanlucmakiola.clockula.domain.time.BootId] of the last boot we repaired. */
    val lastBootId: Pref<String?> = nullableStringPref("last_boot_id")
}
