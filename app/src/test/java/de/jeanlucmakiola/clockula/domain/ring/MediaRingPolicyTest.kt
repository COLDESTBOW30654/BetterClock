package de.jeanlucmakiola.clockula.domain.ring

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.ring.MediaRingPolicy.Stall
import org.junit.jupiter.api.Test
import kotlin.time.Duration

/**
 * The rules that keep a ring another app plays from ever being a silent one:
 * bounded waits, a watchdog that cannot be held off by "buffering", and a
 * route check that refuses whenever the media stream may not be heard.
 */
class MediaRingPolicyTest {

    private val tick = MediaRingPolicy.WATCH_TICK

    private fun run(vararg playback: MediaPlayback): Stall =
        playback.fold(Stall()) { stall, state -> MediaRingPolicy.advance(stall, state, tick) }

    private fun repeat(state: MediaPlayback, over: Duration): Array<MediaPlayback> =
        Array((over / tick).toInt()) { state }

    @Test
    fun `a brief stop is a track change, a long one is a failure`() {
        val brief = run(*repeat(MediaPlayback.STOPPED, MediaRingPolicy.STALL_GRACE - tick))
        val long = run(*repeat(MediaPlayback.STOPPED, MediaRingPolicy.STALL_GRACE))

        assertThat(MediaRingPolicy.shouldFallBack(brief)).isFalse()
        assertThat(MediaRingPolicy.shouldFallBack(long)).isTrue()
    }

    @Test
    fun `an error after the play request ends the start, an older one does not`() {
        val requestedAt = 10_000L

        assertThat(MediaRingPolicy.refusedStart(isError = true, updatedAtMillis = 10_050L, requestedAtMillis = requestedAt)).isTrue()
        assertThat(MediaRingPolicy.refusedStart(isError = true, updatedAtMillis = requestedAt, requestedAtMillis = requestedAt)).isTrue()
        assertThat(MediaRingPolicy.refusedStart(isError = true, updatedAtMillis = 9_000L, requestedAtMillis = requestedAt)).isFalse()
        assertThat(MediaRingPolicy.refusedStart(isError = false, updatedAtMillis = 10_050L, requestedAtMillis = requestedAt)).isFalse()
    }

    @Test
    fun `buffering forever is a failure too`() {
        val brief = run(*repeat(MediaPlayback.TRANSITIONING, MediaRingPolicy.BUFFER_GRACE - tick))
        val forever = run(*repeat(MediaPlayback.TRANSITIONING, MediaRingPolicy.BUFFER_GRACE))

        assertThat(MediaRingPolicy.shouldFallBack(brief)).isFalse()
        assertThat(MediaRingPolicy.shouldFallBack(forever)).isTrue()
    }

    @Test
    fun `alternating buffering and stopping cannot dodge the watchdog`() {
        val states = Array((MediaRingPolicy.BUFFER_GRACE / tick).toInt()) { index ->
            if (index % 2 == 0) MediaPlayback.TRANSITIONING else MediaPlayback.STOPPED
        }

        assertThat(MediaRingPolicy.shouldFallBack(run(*states))).isTrue()
    }

    @Test
    fun `playing resets both clocks`() {
        val stall = run(
            *repeat(MediaPlayback.TRANSITIONING, MediaRingPolicy.BUFFER_GRACE - tick),
            MediaPlayback.PLAYING,
        )

        assertThat(stall).isEqualTo(Stall())
    }

    @Test
    fun `the target is the alarm stream's share of the media stream`() {
        // Alarm at 4 of 7, media max 15: ceil(4/7 * 15) = 9.
        assertThat(MediaRingPolicy.mediaVolumeTarget(alarmIndex = 4, alarmMax = 7, musicMax = 15)).isEqualTo(9)
        assertThat(MediaRingPolicy.mediaVolumeTarget(alarmIndex = 7, alarmMax = 7, musicMax = 15)).isEqualTo(15)
    }

    @Test
    fun `the media stream is never left at zero`() {
        assertThat(MediaRingPolicy.mediaVolumeTarget(alarmIndex = 0, alarmMax = 7, musicMax = 15)).isEqualTo(1)
        assertThat(MediaRingPolicy.mediaVolumeIndex(0f, target = 9)).isEqualTo(1)
    }

    @Test
    fun `the ramp climbs and never passes the target`() {
        val levels = listOf(0f, 0.25f, 0.5f, 0.75f, 1f, 1.5f).map { MediaRingPolicy.mediaVolumeIndex(it, target = 15) }

        assertThat(levels).isInOrder()
        assertThat(levels.max()).isEqualTo(15)
    }

    @Test
    fun `degenerate stream ranges do not throw`() {
        assertThat(MediaRingPolicy.mediaVolumeTarget(alarmIndex = 3, alarmMax = 0, musicMax = 15)).isEqualTo(15)
        assertThat(MediaRingPolicy.mediaVolumeTarget(alarmIndex = 3, alarmMax = 7, musicMax = 0)).isEqualTo(0)
        assertThat(MediaRingPolicy.mediaVolumeIndex(1f, target = 0)).isEqualTo(0)
    }

    @Test
    fun `media is used only on a speaker, and only when Do Not Disturb lets media through`() {
        val speaker = listOf(AudioOutputKind.SPEAKER, AudioOutputKind.NOT_MEDIA)

        assertThat(MediaRoutePolicy.mediaAudible(dndAllowsMedia = true, outputs = speaker)).isTrue()
        assertThat(MediaRoutePolicy.mediaAudible(dndAllowsMedia = false, outputs = speaker)).isFalse()
    }

    @Test
    fun `headphones or an unknown external device route the ring to the alarm sound`() {
        for (kind in listOf(AudioOutputKind.PERSONAL, AudioOutputKind.UNCERTAIN)) {
            val outputs = listOf(AudioOutputKind.SPEAKER, kind)

            assertThat(MediaRoutePolicy.mediaAudible(dndAllowsMedia = true, outputs = outputs)).isFalse()
        }
    }
}
