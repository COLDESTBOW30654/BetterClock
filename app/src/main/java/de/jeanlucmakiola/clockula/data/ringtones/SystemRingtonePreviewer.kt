package de.jeanlucmakiola.clockula.data.ringtones

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.domain.MediaSources
import de.jeanlucmakiola.floret.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A preview over the same `USAGE_ALARM` / `CONTENT_TYPE_SONIFICATION`
 * attributes the ring service uses, so a preview sounds exactly like the alarm
 * will — at the user's own alarm volume, and treated the same way by Do Not
 * Disturb.
 *
 * Deliberately **no** audio-focus request and **no** volume ramp: a preview is
 * not an alarm, and a transient focus gain from a settings screen would be rude
 * (M5 D21). It is non-looping and releases itself on completion.
 */
@Singleton
class SystemRingtonePreviewer @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : RingtonePreviewer {

    private val attributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    @Volatile
    private var player: MediaPlayer? = null

    private val _playing = MutableStateFlow<String?>(null)

    override val playing: StateFlow<String?> = _playing.asStateFlow()

    /** Set by [stop], so a player that finished preparing after it is released too. */
    @Volatile
    private var stopped: Boolean = false

    /**
     * One preview at a time: two taps in quick succession would otherwise both
     * pass a null [player], both suspend in `prepare`, and then both `start` —
     * two alarm tones at once, with the first `MediaPlayer` overwritten and
     * never released (M5 D21).
     */
    private val lock = Mutex()

    /** Plays [uri] once over USAGE_ALARM, stopping anything already playing. */
    override suspend fun play(uri: String) {
        // Another app's track is not something to audition at alarm volume
        // from a settings screen; the picker offers no preview for one.
        if (MediaSources.isMediaSource(uri)) {
            stop()
            return
        }
        val parsed = runCatching { Uri.parse(uri) }.getOrNull() ?: return
        // Stop *before* taking the lock: what is sounding now stops now, and an
        // in-flight `prepare` is told its preview has been superseded.
        stop()
        lock.withLock {
            stopped = false
            // `prepare` is blocking I/O, which is the whole reason this is suspending.
            val prepared = withContext(io) { prepare(parsed) } ?: return
            // Stopped while we were preparing — by the next preview, by taking a
            // row, or by leaving the picker: release rather than start, or the
            // sound would outlive what asked for it (as `RingAudioPlayer` does).
            if (stopped) {
                release(prepared)
                return
            }
            player = prepared
            _playing.value = uri
            prepared.setOnCompletionListener { finished ->
                release(finished)
                if (player === finished) {
                    player = null
                    _playing.value = null
                }
            }
            runCatching { prepared.start() }
        }
    }

    /** Idempotent, and safe to call off a coroutine. */
    override fun stop() {
        stopped = true
        player?.let(::release)
        player = null
        _playing.value = null
    }

    private fun prepare(uri: Uri): MediaPlayer? {
        val candidate = MediaPlayer()
        return runCatching {
            candidate.setAudioAttributes(attributes)
            candidate.setDataSource(context, uri)
            candidate.isLooping = false
            candidate.prepare()
            candidate
        }.getOrElse {
            release(candidate)
            null
        }
    }

    private fun release(player: MediaPlayer) {
        runCatching { player.stop() }
        runCatching { player.release() }
    }
}
