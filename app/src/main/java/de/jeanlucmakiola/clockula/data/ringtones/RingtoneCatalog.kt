package de.jeanlucmakiola.clockula.data.ringtones

import de.jeanlucmakiola.clockula.domain.RingtoneOption

interface RingtoneCatalog {
    /**
     * The sounds bundled with the app, then the device's alarm sounds,
     * title-sorted. The device part is **empty** rather than throwing.
     */
    suspend fun alarmTones(): List<RingtoneOption>

    /** A display title for [uri], or null when the device cannot name it. */
    suspend fun titleOf(uri: String): String?

    /** Whether [uri] can be opened for reading right now. False rather than throwing. */
    suspend fun isPlayable(uri: String): Boolean

    /**
     * Takes a persistable read grant on a SAF-picked document.
     * True when the grant was taken; **false does not mean "reject"** — the
     * caller still stores the URI and discloses that access may lapse.
     */
    suspend fun persistPickedDocument(uri: String): Boolean
}
