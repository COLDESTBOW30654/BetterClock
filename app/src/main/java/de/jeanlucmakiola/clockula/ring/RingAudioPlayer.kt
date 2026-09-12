package de.jeanlucmakiola.clockula.ring

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import de.jeanlucmakiola.clockula.domain.ring.AudioSourcePolicy
import de.jeanlucmakiola.clockula.domain.ring.RingAudio
import de.jeanlucmakiola.clockula.domain.ring.RingtoneSourceKind
import de.jeanlucmakiola.clockula.domain.ring.VolumeRamp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * `MediaPlayer` over `USAGE_ALARM`, plus the ramp loop. The ramp is stepped into
 * [MediaPlayer.setVolume] and **never** into `AudioManager.setStreamVolume`,
 * which would edit the user's own alarm volume and leave it edited.
 *
 * [start] returns false when no audio source could be opened at all — which is
 * what turns forced vibration on (`RingFallbackPolicy`), so neither an alarm
 * nor a timer is ever silent.
 */
class RingAudioPlayer(private val context: Context) {

    private val audioManager: AudioManager = context.getSystemService(AudioManager::class.java)

    private val attributes: AudioAttributes = AudioAttributes.Builder()
        // USAGE_ALARM is what makes Do Not Disturb's alarm exemption apply.
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private var player: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null
    private var ramp: Job? = null

    /** Set by [stop], so a player that finished preparing after it is released too. */
    private var stopped: Boolean = false

    /**
     * Tries the ringing thing's own ringtone, then the device default, then the
     * built-in default. Suspending, because [MediaPlayer.prepare] is blocking I/O and the
     * moment the alarm rings is the worst possible moment to block the main
     * thread with it.
     */
    suspend fun start(scope: CoroutineScope, ringtoneUri: String?, rampSeconds: Int): Boolean {
        stopped = false
        val prepared = withContext(Dispatchers.IO) {
            sources(ringtoneUri).firstNotNullOfOrNull { prepare(it) }
        } ?: return false

        // Stopped while we were preparing: release rather than start, or the ring
        // would outlive the dismissal that asked for it.
        if (stopped) {
            release(prepared)
            return false
        }
        player = prepared

        requestFocus()
        val rampFor = rampSeconds.coerceAtLeast(0).seconds
        val initial = VolumeRamp.levelAt(Duration.ZERO, rampFor)
        // The level is set before the first sample plays, so a ramp from silence
        // does not begin with a burst at full volume.
        runCatching { prepared.setVolume(initial, initial) }
        runCatching { prepared.start() }
        ramp = scope.launch {
            var elapsed = Duration.ZERO
            while (isActive && elapsed < rampFor) {
                delay(RingAudio.RAMP_TICK)
                elapsed += RingAudio.RAMP_TICK
                val level = VolumeRamp.levelAt(elapsed, rampFor)
                runCatching { player?.setVolume(level, level) }
            }
        }
        return true
    }

    fun stop() {
        stopped = true
        ramp?.cancel()
        ramp = null
        player?.let(::release)
        player = null
        abandonFocus()
    }

    /**
     * The order is [AudioSourcePolicy]'s, so the decision — including the silent
     * sentinel's empty list, which is what forces vibration (M5 D18) — lives in
     * a pure object a JVM test can enumerate rather than in this file.
     */
    private fun sources(ringtoneUri: String?): List<Uri> =
        AudioSourcePolicy.sourcesFor(ringtoneUri).mapNotNull { kind ->
            when (kind) {
                RingtoneSourceKind.ALARM_OWN -> ringtoneUri?.let(Uri::parse)
                RingtoneSourceKind.DEVICE_DEFAULT ->
                    RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
                RingtoneSourceKind.BUILT_IN_DEFAULT ->
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            }
        }

    /**
     * A prepared, not-yet-started player, or null. A source that throws has its
     * player released here: one leaked [MediaPlayer] per unusable fallback is
     * still a leak, and there are three fallbacks.
     */
    private fun prepare(uri: Uri): MediaPlayer? {
        val candidate = MediaPlayer()
        return runCatching {
            candidate.setAudioAttributes(attributes)
            candidate.setDataSource(context, uri)
            candidate.isLooping = true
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

    /** GAIN_TRANSIENT: an alarm interrupts what is playing; it does not duck it. */
    private fun requestFocus() {
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .build()
        focusRequest = request
        runCatching { audioManager.requestAudioFocus(request) }
    }

    private fun abandonFocus() {
        focusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
        focusRequest = null
    }
}
