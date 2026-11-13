package de.jeanlucmakiola.clockula.domain.ring

import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** What another app's session reports, reduced to what the watchdog needs. */
enum class MediaPlayback {
    PLAYING,

    /** Buffering, connecting or skipping — on the way back to [PLAYING], or stuck. */
    TRANSITIONING,
    STOPPED,
}

/**
 * The rules for a ring another app plays. That app is a dependency Clockula
 * cannot vouch for, so every wait is bounded and every failure ends in the
 * ordinary alarm sound rather than in silence.
 */
object MediaRingPolicy {
    /** How long the app's library service may take to accept the connection. */
    val CONNECT_TIMEOUT: Duration = 5.seconds

    /**
     * How long, once asked, the app may take to actually start playing — a
     * cold-started streaming app has to load and buffer first.
     */
    val START_TIMEOUT: Duration = 15.seconds

    /** How long an app that is already playing gets to honour the pause before the ring's own request. */
    val PAUSE_SETTLE: Duration = 2.seconds

    /** How often a playing ring checks the app is still playing. */
    val WATCH_TICK: Duration = 1.seconds

    /**
     * How long playback may stay stopped before the ring falls back. Track
     * changes pass through non-playing states briefly; a dropped connection or
     * an end of playlist does not come back.
     */
    val STALL_GRACE: Duration = 5.seconds

    /**
     * How long playback may go without *playing* at all — re-buffering
     * included. A stream that lost its network buffers forever, and "buffering"
     * must not be a way for an alarm to stay silent.
     */
    val BUFFER_GRACE: Duration = 15.seconds

    /** The watchdog's two clocks, advanced one tick at a time. */
    data class Stall(val stopped: Duration = Duration.ZERO, val notPlaying: Duration = Duration.ZERO)

    fun advance(stall: Stall, playback: MediaPlayback, tick: Duration): Stall = when (playback) {
        MediaPlayback.PLAYING -> Stall()
        MediaPlayback.TRANSITIONING -> Stall(stopped = Duration.ZERO, notPlaying = stall.notPlaying + tick)
        MediaPlayback.STOPPED -> Stall(stopped = stall.stopped + tick, notPlaying = stall.notPlaying + tick)
    }

    fun shouldFallBack(stall: Stall): Boolean = stall.stopped >= STALL_GRACE || stall.notPlaying >= BUFFER_GRACE

    /**
     * Whether the app turned down the ring's play request, so the start can
     * fall back now instead of waiting out [START_TIMEOUT]. YouTube without
     * Premium does this at once. Only an error reported at or after
     * [requestedAtMillis] counts: one left over from the user's own listening
     * says nothing about this request. Both times are `elapsedRealtime`, which
     * is what `PlaybackState` stamps its updates with.
     */
    fun refusedStart(isError: Boolean, updatedAtMillis: Long, requestedAtMillis: Long): Boolean =
        isError && updatedAtMillis >= requestedAtMillis

    /**
     * The media-stream index a fully ramped ring plays at.
     *
     * Another app's playback is on the *media* stream, which the user may have
     * at zero. The alarm's own loudness is what they chose for being woken, so
     * the target is the alarm stream's fraction carried over to the media
     * stream — never below 1, or a muted media stream would be a silent alarm.
     */
    fun mediaVolumeTarget(alarmIndex: Int, alarmMax: Int, musicMax: Int): Int {
        if (musicMax <= 0) return 0
        val fraction = if (alarmMax > 0) alarmIndex.coerceIn(0, alarmMax).toFloat() / alarmMax else 1f
        return ceil(fraction * musicMax).toInt().coerceIn(1, musicMax)
    }

    /** The index for a ramp [level] (`VolumeRamp.MIN_LEVEL`..1) on the way to [target]. */
    fun mediaVolumeIndex(level: Float, target: Int): Int {
        if (target <= 0) return 0
        return (level.coerceIn(0f, 1f) * target).roundToInt().coerceIn(1, target)
    }
}

/** Where the media stream would come out, as far as the ring needs to know. */
enum class AudioOutputKind {
    /** The phone's speaker, or a device that is a speaker by its type. */
    SPEAKER,

    /** Headphones, headsets, hearing aids: audible to one person, maybe not on their head. */
    PERSONAL,

    /**
     * External, and the type does not say what it is — a classic Bluetooth
     * (A2DP) device is a speaker or headphones alike, and HDMI may be a TV that
     * is off.
     */
    UNCERTAIN,

    /** Not a route media plays to (the earpiece, telephony). */
    NOT_MEDIA,
}

/**
 * Whether a ring another app plays will be heard. That app plays as media,
 * not as an alarm, so it gets neither the alarm's Do Not Disturb exemption nor
 * its forced speaker route — and its session reports "playing" either way.
 * When either is in doubt the ring uses Clockula's own alarm sound instead.
 */
object MediaRoutePolicy {
    fun mediaAudible(dndAllowsMedia: Boolean, outputs: List<AudioOutputKind>): Boolean =
        dndAllowsMedia && outputs.none { it == AudioOutputKind.PERSONAL || it == AudioOutputKind.UNCERTAIN }
}
