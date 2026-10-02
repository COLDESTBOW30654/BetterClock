package de.jeanlucmakiola.clockula.data.ringtones

import de.jeanlucmakiola.clockula.domain.MediaApp
import de.jeanlucmakiola.clockula.domain.MediaEntry

/**
 * Other apps' music libraries, as Android's `MediaBrowserService` shares them.
 * The picker's seam: browsing for a ring sound. Playing one at ring time is
 * the ring path's business, not this one's.
 */
interface MediaLibrary {
    /** The apps that share a library, label-sorted. **Empty** rather than throwing. */
    suspend fun apps(): List<MediaApp>

    /**
     * The children of [parentId] in [app]'s library, or of its root when
     * [parentId] is null. **Null** when the app refuses — many big streaming
     * apps answer only callers they have allowlisted.
     */
    suspend fun children(app: MediaApp, parentId: String?): List<MediaEntry>?

    /** Drops any open connection. Idempotent. */
    fun release()
}
