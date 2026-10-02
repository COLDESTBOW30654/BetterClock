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

    /** Live media rings per package. */
    private val holders = mutableMapOf<String, Int>()

    fun acquire(packageName: String, audioManager: AudioManager) {
        if (holders.isEmpty()) {
            savedMusicVolume = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrNull()
        }
        holders[packageName] = (holders[packageName] ?: 0) + 1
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
            savedMusicVolume?.let { saved ->
                runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, saved, 0) }
            }
            savedMusicVolume = null
        }
        return packageName !in holders
    }
}
