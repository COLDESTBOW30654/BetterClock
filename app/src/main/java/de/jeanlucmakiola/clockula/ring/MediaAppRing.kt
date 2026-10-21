package de.jeanlucmakiola.clockula.ring

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock
import de.jeanlucmakiola.clockula.data.ringtones.connectMediaBrowser
import de.jeanlucmakiola.clockula.domain.MediaSourceRef
import de.jeanlucmakiola.clockula.domain.ring.MediaPlayback
import de.jeanlucmakiola.clockula.domain.ring.MediaRingPolicy
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A ring that another app plays: Clockula connects to that app's
 * `MediaBrowserService`, asks its session to play [ref], and reports what the
 * session says. Clockula itself opens no audio and needs no network — the
 * music app streams with its own permissions.
 *
 * Unlike [RingAudioPlayer]'s own player this one **does** move a stream volume:
 * the other app plays on the media stream, which the user may have at zero, so
 * the ramp is stepped into `STREAM_MUSIC`. [MediaRingRegistry] keeps the user's
 * own level and puts it back when the last media ring ends.
 *
 * Main thread only: `MediaBrowser` delivers its callbacks on the thread that
 * connected it, and both ring services run on `Dispatchers.Main`.
 */
internal class MediaAppRing(private val context: Context, private val ref: MediaSourceRef) {

    private val audioManager: AudioManager = context.getSystemService(AudioManager::class.java)

    private var browser: MediaBrowser? = null
    private var controller: MediaController? = null

    /** The fully ramped media index, fixed when the ring starts. */
    private var target: Int = 0

    private var holding: Boolean = false

    /** The app's service went away mid-ring: nothing it reports any more is trustworthy. */
    private var connectionLost: Boolean = false

    private var stopped: Boolean = false

    /**
     * Connects, asks the app to play, and waits until it says it is playing.
     * False on any failure along the way — the caller falls back — and false
     * if [stop] arrived meanwhile.
     */
    suspend fun start(): Boolean {
        val connected = withTimeoutOrNull(MediaRingPolicy.CONNECT_TIMEOUT) {
            connectMediaBrowser(
                context = context,
                component = ComponentName(ref.app.packageName, ref.app.serviceClass),
                onSuspended = { connectionLost = true },
            )
        }
        if (connected == null || stopped) {
            connected?.let { runCatching { it.disconnect() } }
            return false
        }
        browser = connected
        val session = runCatching { MediaController(context, connected.sessionToken) }.getOrNull() ?: return false
        controller = session

        MediaRingRegistry.acquire(ref.app.packageName, audioManager)
        holding = true
        target = MediaRingPolicy.mediaVolumeTarget(
            alarmIndex = audioManager.getStreamVolume(AudioManager.STREAM_ALARM),
            alarmMax = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM),
            musicMax = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
        )
        // Quiet before the first sample, so a ramp does not open with a burst.
        setLevel(0f)

        val controls = session.transportControls
        // Already playing — the user's own music in that same app: pause it
        // first, so that "playing" afterwards means the ring's request was
        // honoured, not that nothing changed.
        if (playbackState() == PlaybackState.STATE_PLAYING) {
            runCatching { controls.pause() }
            withTimeoutOrNull(MediaRingPolicy.PAUSE_SETTLE) {
                while (!stopped && playbackState() == PlaybackState.STATE_PLAYING) delay(POLL_MILLIS)
            }
        }
        if (stopped) return false
        val requestedAt = SystemClock.elapsedRealtime()
        runCatching {
            if (ref.mediaId != null) controls.playFromMediaId(ref.mediaId, null) else controls.play()
        }.onFailure { return false }

        return withTimeoutOrNull(MediaRingPolicy.START_TIMEOUT) {
            // Strictly PLAYING here: an app stuck buffering a stream it cannot
            // reach must not count as a ring that started.
            while (!stopped && playbackState() != PlaybackState.STATE_PLAYING) {
                if (connectionLost || refused(requestedAt)) return@withTimeoutOrNull false
                delay(POLL_MILLIS)
            }
            !stopped
        } ?: false
    }

    private fun refused(requestedAt: Long): Boolean {
        val state = runCatching { controller?.playbackState }.getOrNull() ?: return false
        return MediaRingPolicy.refusedStart(
            isError = state.state == PlaybackState.STATE_ERROR,
            updatedAtMillis = state.lastPositionUpdateTime,
            requestedAtMillis = requestedAt,
        )
    }

    fun playback(): MediaPlayback {
        if (connectionLost) return MediaPlayback.STOPPED
        return when (playbackState()) {
            PlaybackState.STATE_PLAYING -> MediaPlayback.PLAYING
            in TRANSITIONING_STATES -> MediaPlayback.TRANSITIONING
            else -> MediaPlayback.STOPPED
        }
    }

    /** One step of the ramp, `0f`..`1f`, mapped onto the media stream; writes only a changed index. */
    fun setLevel(level: Float) {
        if (!holding) return
        val index = MediaRingPolicy.mediaVolumeIndex(level, target)
        MediaRingRegistry.setLevel(index, audioManager)
    }

    /** Pauses the app (unless another ring still uses it), disconnects, releases the volume. Idempotent. */
    fun stop() {
        stopped = true
        val last = if (holding) MediaRingRegistry.release(ref.app.packageName, audioManager) else false
        holding = false
        // Paused rather than stopped: the user's queue in that app is theirs,
        // and pausing leaves it where the alarm found it.
        if (last) controller?.let { runCatching { it.transportControls.pause() } }
        controller = null
        browser?.let { runCatching { it.disconnect() } }
        browser = null
    }

    private fun playbackState(): Int? = runCatching { controller?.playbackState?.state }.getOrNull()

    private companion object {
        const val POLL_MILLIS = 250L

        val TRANSITIONING_STATES = setOf(
            PlaybackState.STATE_BUFFERING,
            PlaybackState.STATE_CONNECTING,
            PlaybackState.STATE_SKIPPING_TO_NEXT,
            PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
            PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM,
        )
    }
}
