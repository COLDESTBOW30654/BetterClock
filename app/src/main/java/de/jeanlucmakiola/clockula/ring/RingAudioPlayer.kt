package de.jeanlucmakiola.clockula.ring

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import de.jeanlucmakiola.clockula.data.ringtones.BundledTones
import de.jeanlucmakiola.clockula.domain.MediaSources
import de.jeanlucmakiola.clockula.domain.ring.AudioSourcePolicy
import de.jeanlucmakiola.clockula.domain.ring.MediaRingPolicy
import de.jeanlucmakiola.clockula.domain.ring.RingtoneSourceKind
import de.jeanlucmakiola.floret.ring.TonePlayer
import de.jeanlucmakiola.floret.ring.VolumeRamp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * floret-kit's [TonePlayer] over the ringing thing's sources, plus a ring
 * another app plays ([MediaAppRing]) in front of it. The ramp never edits the
 * user's own alarm volume; a ring another app plays is the one exception.
 *
 * [start] does not wait for the sound: opening one can take seconds when
 * another app plays it, and the caller has a notification to post and a
 * vibration to start meanwhile. When no audio source could be opened at all it
 * calls `onSilenced` — which is what turns forced vibration on
 * (`RingFallbackPolicy`), so neither an alarm nor a timer is ever silent.
 */
class RingAudioPlayer(private val context: Context) {

    private val tones = TonePlayer(context)

    private val routes by lazy { MediaRouteCheck(context) }

    private var ramp: Job? = null

    /** Set while another app plays the ring ([MediaAppRing]). */
    private var mediaRing: MediaAppRing? = null
    private var watchdog: Job? = null

    /**
     * Which ring is live. [start] and [stop] both move it on, so work a ring
     * left in flight — a music app that answers late — sees it is no longer
     * wanted and releases what it opened rather than starting it. A `prepare`
     * in flight is [TonePlayer]'s, guarded by its own counter, which [stop]
     * moves on too.
     */
    private var generation: Int = 0

    /**
     * Starts the ring: the ringing thing's own sound, then the device default,
     * then the built-in default. A sound another app plays ([MediaSources]) is
     * tried first and falls back to the same chain — at the start when the app
     * will not play or would not be heard, and mid-ring when it stops.
     *
     * [onSilenced] is called, at most once, when that chain found no sound at
     * all; never after [stop].
     *
     * [rampFrom] picks the ramp up partway, for a ring that is restarted rather
     * than new — a timer ring handed from one timer to another, or back after an
     * alarm held it — so the volume carries on rather than dropping back to a
     * whisper. Past the ramp's end it starts at full volume.
     */
    fun start(
        scope: CoroutineScope,
        ringtoneUri: String?,
        rampSeconds: Int,
        onSilenced: () -> Unit,
        rampFrom: Duration = Duration.ZERO,
    ) {
        stop()
        val ring = generation
        val rampFor = rampSeconds.coerceAtLeast(0).seconds
        val rampStart = rampFrom.coerceAtLeast(Duration.ZERO)
        scope.launch {
            val audible = startMedia(ring, scope, ringtoneUri, rampFor, rampStart, onSilenced) ||
                startPlayer(ring, scope, ringtoneUri, rampFor, rampStart, onSilenced)
            if (!audible && ring == generation) onSilenced()
        }
    }

    fun stop() {
        generation++
        watchdog?.cancel()
        watchdog = null
        ramp?.cancel()
        ramp = null
        mediaRing?.stop()
        mediaRing = null
        tones.stop()
    }

    /** False when there is no media source, or it would not be heard, or the app would not play. */
    private suspend fun startMedia(
        ring: Int,
        scope: CoroutineScope,
        ringtoneUri: String?,
        rampFor: Duration,
        rampStart: Duration,
        onSilenced: () -> Unit,
    ): Boolean {
        val ref = MediaSources.decode(ringtoneUri) ?: return false
        // Media plays where media is routed and as Do Not Disturb treats media:
        // into headphones nobody is wearing, or muted. The app reports
        // "playing" either way, so this is asked before rather than after.
        if (!routes.mediaAudible()) return false
        val media = MediaAppRing(context, ref)
        mediaRing = media
        val started = try {
            media.start()
        } catch (cancelled: CancellationException) {
            media.stop()
            throw cancelled
        } catch (_: Exception) {
            false
        }
        if (started && ring == generation) {
            watchMedia(ring, scope, media, ringtoneUri, rampFor, rampStart, onSilenced)
            return true
        }
        media.stop()
        if (mediaRing === media) mediaRing = null
        return false
    }

    /**
     * The ordinary chain, through [TonePlayer]: a player that errors once it is
     * playing hands the ring to the sources after its own, unramped, and to
     * [onSilenced] when none is left — a ring never goes quiet mid-alarm.
     */
    private suspend fun startPlayer(
        ring: Int,
        scope: CoroutineScope,
        ringtoneUri: String?,
        rampFor: Duration,
        rampStart: Duration,
        onSilenced: () -> Unit,
    ): Boolean {
        if (ring != generation) return false
        return tones.play(scope, sources(ringtoneUri), rampFor, rampStart, onSilenced)
    }

    /**
     * Ramps the media stream and watches the other app keep playing — and keep
     * being heard. A stall ([MediaRingPolicy.shouldFallBack]: the app crashed,
     * lost its stream, reached the end of the playlist, someone paused it) or a
     * route change (headphones connected, Do Not Disturb switched on) hands the
     * ring to the ordinary chain, unramped: the user has been woken gently already.
     */
    private fun watchMedia(
        ring: Int,
        scope: CoroutineScope,
        media: MediaAppRing,
        ringtoneUri: String?,
        rampFor: Duration,
        rampStart: Duration,
        onSilenced: () -> Unit,
    ) {
        media.setLevel(VolumeRamp.levelAt(rampStart, rampFor))
        ramp = VolumeRamp.launch(scope, rampFor, rampStart, media::setLevel)
        watchdog = scope.launch {
            var stall = MediaRingPolicy.Stall()
            while (isActive && ring == generation) {
                delay(MediaRingPolicy.WATCH_TICK)
                stall = MediaRingPolicy.advance(stall, media.playback(), MediaRingPolicy.WATCH_TICK)
                if (MediaRingPolicy.shouldFallBack(stall) || !routes.mediaAudible()) break
            }
            if (!isActive || ring != generation) return@launch
            ramp?.cancel()
            ramp = null
            media.stop()
            mediaRing = null
            if (!startPlayer(ring, scope, ringtoneUri, Duration.ZERO, Duration.ZERO, onSilenced) && ring == generation) onSilenced()
        }
    }

    /**
     * The order is [AudioSourcePolicy]'s, so the decision — including the silent
     * sentinel's empty list, which is what forces vibration (M5 D18) — lives in
     * a pure object a JVM test can enumerate rather than in this file.
     */
    private fun sources(ringtoneUri: String?): List<Uri> =
        AudioSourcePolicy.sourcesFor(ringtoneUri).mapNotNull { kind ->
            when (kind) {
                RingtoneSourceKind.ALARM_OWN -> ringtoneUri?.let { BundledTones.playable(context, it) }
                // Not a URI a player can open: [start] has already tried it.
                RingtoneSourceKind.MEDIA_APP -> null
                RingtoneSourceKind.DEVICE_DEFAULT ->
                    RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
                RingtoneSourceKind.BUILT_IN_DEFAULT ->
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            }
        }
}
