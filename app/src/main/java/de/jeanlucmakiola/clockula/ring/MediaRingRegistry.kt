package de.jeanlucmakiola.clockula.ring

import android.media.AudioManager

/**
 * Process-wide bookkeeping for the rings other apps play. An alarm and a timer
 * can both be [MediaAppRing]s at once, and a ring service can restart its ring
 * in place, so neither may treat the media volume it finds as the user's own,
 * nor pause an app another ring is still using.
 *
 * Main thread only, like both ring services.
 */
internal object MediaRingRegistry {

    /** The user's media volume from before the first live media ring; null while none is live. */
    private var savedMusicVolume: Int? = null
    private var lastRingVolume: Int? = null
    private var userChangedVolume: Boolean = false

    /** Live media rings per package. */
    private val holders = mutableMapOf<String, Int>()

    fun acquire(packageName: String, audioManager: AudioManager) {
        if (holders.isEmpty()) {
            savedMusicVolume = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrNull()
            lastRingVolume = null
            userChangedVolume = false
        }
        holders[packageName] = (holders[packageName] ?: 0) + 1
    }

    /** Stop controlling the stream as soon as another actor changes it. */
    fun setLevel(index: Int, audioManager: AudioManager) {
        if (userChangedVolume) return
        val current = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrNull() ?: return
        if (lastRingVolume != null && current != lastRingVolume) {
            userChangedVolume = true
            return
        }
        if (current == index) {
            lastRingVolume = index
            return
        }
        if (runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0) }.isSuccess) {
            lastRingVolume = index
        }
    }

    /**
     * Drops one hold on [packageName]. True when no other live ring still uses
     * that app, so it is the caller's to pause. The user's media volume comes
     * back with the last hold.
     */
    fun release(packageName: String, audioManager: AudioManager): Boolean {
        val count = holders[packageName] ?: return false
        if (count > 1) holders[packageName] = count - 1 else holders.remove(packageName)
        if (holders.isEmpty()) {
            val current = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrNull()
            if (!userChangedVolume && current != null && current == lastRingVolume) {
                savedMusicVolume?.let { saved ->
                    runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, saved, 0) }
                }
            }
            savedMusicVolume = null
            lastRingVolume = null
            userChangedVolume = false
        }
        return packageName !in holders
    }
}
