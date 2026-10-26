package de.jeanlucmakiola.clockula.domain.timer

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.Ringtones
import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.expiredTimer
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * §5.4 — 20 cases. The whole audio arbitration as a pure function of current
 * state (D9): an alarm ringing wins, and the timer's ring is **deferred, not
 * lost**, because nothing has to re-arm it. One session is one window (D10),
 * and auto-silence stops the noise while leaving the row EXPIRED (D11).
 */
class TimerRingPolicyTest {

    private val now: Instant = T0
    private val defaults = ClockDefaults()

    private fun expiredReading(id: Long = 7L, ringtoneUri: String? = null, sortOrder: Int = 0) =
        TimerReading(
            timer = expiredTimer(id = id, ringtoneUri = ringtoneUri, sortOrder = sortOrder),
            mode = TimerMode.EXPIRED,
            remaining = Duration.ZERO,
        )

    private fun decide(
        expired: List<TimerReading> = listOf(expiredReading()),
        defaults: ClockDefaults = this.defaults,
        alarmIsRinging: Boolean = false,
        soundingSince: Instant? = null,
        at: Instant = now,
    ): TimerRingOutcome = TimerRingPolicy.decide(expired, defaults, alarmIsRinging, soundingSince, at)

    private fun TimerRingOutcome.sound(): TimerRingDecision.Sound = decision as TimerRingDecision.Sound

    /** §5.4 #1 */
    @Test
    fun `nothing expired closes the session`() {
        val outcome = decide(expired = emptyList(), soundingSince = now - 30.seconds)

        assertThat(outcome).isEqualTo(TimerRingOutcome(TimerRingDecision.Silent, soundingSince = null))
    }

    /** §5.4 #2 */
    @Test
    fun `an expired timer with the audio free opens a session now`() {
        val outcome = decide()

        assertThat(outcome.sound().subjectId to outcome.soundingSince).isEqualTo(7L to now)
    }

    /** §5.4 #3 */
    @Test
    fun `the timer's own ringtone beats the app default`() {
        val outcome = decide(
            expired = listOf(expiredReading(ringtoneUri = "content://mine")),
            defaults = defaults.copy(timerRingtoneUri = "content://theirs"),
        )

        assertThat(outcome.sound().settings.ringtoneUri).isEqualTo("content://mine")
    }

    /** §5.4 #4 */
    @Test
    fun `a timer with no ringtone inherits the app default`() {
        val outcome = decide(defaults = defaults.copy(timerRingtoneUri = "content://theirs"))

        assertThat(outcome.sound().settings.ringtoneUri).isEqualTo("content://theirs")
    }

    /** §5.4 #5 */
    @Test
    fun `the silent sentinel is carried through unchanged`() {
        val outcome = decide(expired = listOf(expiredReading(ringtoneUri = Ringtones.SILENT_URI)))

        assertThat(outcome.sound().settings.ringtoneUri).isEqualTo(Ringtones.SILENT_URI)
    }

    /** §5.4 #6, #22: the timers' own vibration setting, never the alarms'. */
    @Test
    fun `vibration comes from the timer default, not the alarm default`() {
        val off = decide(defaults = defaults.copy(vibrate = true, timerVibrate = false))
        val on = decide(defaults = defaults.copy(vibrate = false, timerVibrate = true))

        assertThat(off.sound().settings.vibrate).isFalse()
        assertThat(on.sound().settings.vibrate).isTrue()
    }

    /** §5.4 #7, #22: the timers' own ramp, never the alarms'. */
    @Test
    fun `the ramp comes from the timer default, not the alarm default`() {
        val flat = decide(defaults = defaults.copy(volumeRampSeconds = 30, timerVolumeRampSeconds = 0))
        val ramped = decide(defaults = defaults.copy(volumeRampSeconds = 0, timerVolumeRampSeconds = 20))

        assertThat(flat.sound().settings.rampSeconds).isEqualTo(0)
        assertThat(ramped.sound().settings.rampSeconds).isEqualTo(20)
    }

    @Test
    fun `a ring restarted mid-session picks its ramp up where the window says it is`() {
        val window = 25.minutes
        assertThat(TimerRing.rampElapsed(silenceIn = null, window)).isEqualTo(Duration.ZERO)
        assertThat(TimerRing.rampElapsed(silenceIn = window, window)).isEqualTo(Duration.ZERO)
        assertThat(TimerRing.rampElapsed(silenceIn = window - 12.seconds, window))
            .isEqualTo(12.seconds)
        // More left than the window (a clock change) never ramps backwards.
        assertThat(TimerRing.rampElapsed(silenceIn = window + 5.seconds, window))
            .isEqualTo(Duration.ZERO)
    }

    /** §5.4 #8 */
    @Test
    fun `a session already sounding is not restarted`() {
        val opened = now - 30.seconds

        val outcome = decide(soundingSince = opened)

        assertThat((outcome.decision is TimerRingDecision.Sound) to outcome.soundingSince)
            .isEqualTo(true to opened)
    }

    /** §5.4 #9 */
    @Test
    fun `a second timer expiring mid-session inherits the window`() {
        val opened = now - 30.seconds

        val outcome = decide(
            expired = listOf(expiredReading(id = 7L), expiredReading(id = 8L, sortOrder = 1)),
            soundingSince = opened,
        )

        assertThat(outcome.soundingSince).isEqualTo(opened)
    }

    /** §5.4 #10 */
    @Test
    fun `an alarm ringing suppresses the audio and opens no session`() {
        val outcome = decide(alarmIsRinging = true)

        assertThat(outcome)
            .isEqualTo(TimerRingOutcome(TimerRingDecision.Suppressed(7L), soundingSince = null))
    }

    /** §5.4 #11 */
    @Test
    fun `an alarm ringing over a sounding timer leaves its anchor alone`() {
        val opened = now - 30.seconds

        val outcome = decide(alarmIsRinging = true, soundingSince = opened)

        assertThat(outcome)
            .isEqualTo(TimerRingOutcome(TimerRingDecision.Suppressed(7L), soundingSince = opened))
    }

    /** §5.4 #12 */
    @Test
    fun `a suppressed timer sounds as soon as the alarm's cycle closes`() {
        val suppressed = decide(alarmIsRinging = true)

        val released = decide(alarmIsRinging = false, soundingSince = suppressed.soundingSince)

        assertThat(released).isEqualTo(
            TimerRingOutcome(
                TimerRingDecision.Sound(
                    subjectId = 7L,
                    settings = released.sound().settings,
                    silenceAt = now + ClockDefaults().timerSilenceAfter,
                    openedAt = now,
                ),
                soundingSince = now,
            ),
        )
    }

    /** §5.4 #13 */
    @Test
    fun `an alarm ringing over no expired timer opens no session at all`() {
        val ringing = decide(expired = emptyList(), alarmIsRinging = true)

        val stopped = decide(expired = emptyList(), soundingSince = ringing.soundingSince)

        assertThat(listOf(ringing.soundingSince, stopped.soundingSince)).containsExactly(null, null)
    }

    /** §5.4 #14 */
    @Test
    fun `a session that has run its window auto-silences`() {
        val opened = now - ClockDefaults().timerSilenceAfter

        val outcome = decide(soundingSince = opened)

        // The anchor moves back past the longest window, so the session stays run out (#17).
        assertThat(outcome).isEqualTo(
            TimerRingOutcome(TimerRingDecision.AutoSilenced(7L), soundingSince = now - SilenceAfter.HARD_STOP),
        )
    }

    /** §5.4 #15 */
    @Test
    fun `auto-silence is decided before suppression`() {
        val opened = now - ClockDefaults().timerSilenceAfter

        val outcome = decide(alarmIsRinging = true, soundingSince = opened)

        assertThat(outcome.decision).isEqualTo(TimerRingDecision.AutoSilenced(7L))
    }

    /** §5.4 #16 */
    @Test
    fun `an auto-silenced session does not restart a minute later`() {
        val silenced = decide(soundingSince = now - ClockDefaults().timerSilenceAfter)

        val outcome = decide(soundingSince = silenced.soundingSince, at = now + 1.minutes)

        assertThat(outcome).isEqualTo(
            TimerRingOutcome(TimerRingDecision.AutoSilenced(7L), soundingSince = silenced.soundingSince),
        )
    }

    /** §5.4 #17 */
    @Test
    fun `resetting the last expired timer closes an auto-silenced session`() {
        val outcome =
            decide(expired = emptyList(), soundingSince = now - ClockDefaults().timerSilenceAfter)

        assertThat(outcome).isEqualTo(TimerRingOutcome(TimerRingDecision.Silent, soundingSince = null))
    }

    /** §5.4 #18 */
    @Test
    fun `a negative session age is inside the window, not past it`() {
        val opened = now + 10.minutes

        val outcome = decide(soundingSince = opened)

        assertThat(outcome.decision).isInstanceOf(TimerRingDecision.Sound::class.java)
    }

    /** §5.4 #19 */
    @Test
    fun `the window closes ten minutes after the audio opened`() {
        val outcome = decide()

        assertThat(outcome.sound().silenceAt).isEqualTo(now + ClockDefaults().timerSilenceAfter)
    }

    /** §5.4 #20 */
    @Test
    fun `the subject is the expired timer with the lower sort order`() {
        val outcome = decide(
            expired = listOf(
                expiredReading(id = 9L, sortOrder = 2),
                expiredReading(id = 4L, sortOrder = 5),
            ),
        )

        assertThat(outcome.sound().subjectId).isEqualTo(9L)
    }

    // --- #17: the window is the timer's own "Silence after" setting ---

    @Test
    fun `the window is the timer setting, not the alarm's`() {
        val custom = defaults.copy(timerSilenceAfterMinutes = 25, alarmSilenceAfterMinutes = 1)

        val outcome = decide(defaults = custom)

        assertThat(outcome.sound().silenceAt).isEqualTo(now + 25.minutes)
    }

    @Test
    fun `a shorter window auto-silences a session the default would keep`() {
        val custom = defaults.copy(timerSilenceAfterMinutes = 1)

        val outcome = decide(defaults = custom, soundingSince = now - 1.minutes)

        assertThat(outcome.decision).isEqualTo(TimerRingDecision.AutoSilenced(7L))
    }

    @Test
    fun `Never sounds up to the hard stop and no further`() {
        val never = defaults.copy(timerSilenceAfterMinutes = SilenceAfter.NEVER)

        val sounding = decide(defaults = never, soundingSince = now - 59.minutes)
        val silenced = decide(defaults = never, soundingSince = now - SilenceAfter.HARD_STOP)

        assertThat(sounding.sound().silenceAt).isEqualTo(now - 59.minutes + SilenceAfter.HARD_STOP)
        assertThat(silenced.decision).isEqualTo(TimerRingDecision.AutoSilenced(7L))
    }

    @Test
    fun `raising silence-after does not restart a session that already went quiet`() {
        val short = defaults.copy(timerSilenceAfterMinutes = 1)
        val silenced = decide(defaults = short, soundingSince = now - 1.minutes)

        val raised = decide(
            defaults = defaults.copy(timerSilenceAfterMinutes = SilenceAfter.NEVER),
            soundingSince = silenced.soundingSince,
            at = now + 4.minutes,
        )

        assertThat(raised.decision).isEqualTo(TimerRingDecision.AutoSilenced(7L))
    }

    @Test
    fun `changing silence-after mid-session moves the window but not the session`() {
        val opened = now - 2.minutes

        val sound = decide(defaults = defaults.copy(timerSilenceAfterMinutes = 25), soundingSince = opened).sound()

        assertThat(sound.openedAt).isEqualTo(opened)
        assertThat(sound.silenceAt).isEqualTo(opened + 25.minutes)
    }
}
