package de.jeanlucmakiola.clockula.domain.alarm

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * "Never to silence" is the alarm app's one non-negotiable, so it is asserted
 * over the whole truth table rather than at a representative point.
 */
class RingPoliciesTest {

    private fun caps(
        exact: Boolean = true,
        fullScreen: Boolean = true,
        notifications: Boolean = true,
    ) = CapabilitySnapshot(
        canScheduleExactAlarms = exact,
        canUseFullScreenIntent = fullScreen,
        notificationsEnabled = notifications,
    )

    private val allCapabilities: List<CapabilitySnapshot> =
        listOf(true, false).flatMap { exact ->
            listOf(true, false).flatMap { fullScreen ->
                listOf(true, false).map { notifications -> caps(exact, fullScreen, notifications) }
            }
        }

    @Test
    fun `a permitted full-screen intent is used`() {
        val presentation = RingPresentationPolicy.forCapabilities(caps(fullScreen = true))

        assertThat(presentation.useFullScreenIntent).isTrue()
    }

    @Test
    fun `a denied full-screen intent degrades to a heads-up notification`() {
        val presentation = RingPresentationPolicy.forCapabilities(caps(fullScreen = false))

        assertThat(presentation.useFullScreenIntent).isFalse()
        assertThat(presentation.headsUp).isTrue()
    }

    @Test
    fun `disabled notifications do not mute the alarm`() {
        val presentation = RingPresentationPolicy.forCapabilities(caps(notifications = false))

        assertThat(presentation.soundsAnyway).isTrue()
    }

    @Test
    fun `the alarm sounds under every combination of capabilities`() {
        val silent = allCapabilities.filterNot { RingPresentationPolicy.forCapabilities(it).soundsAnyway }

        assertThat(silent).isEmpty()
    }

    @Test
    fun `no audio source forces vibration on even when the alarm has it switched off`() {
        val required = RingFallbackPolicy.vibrationRequired(audioAvailable = false, vibrateSetting = false)

        assertThat(required).isTrue()
    }

    @Test
    fun `an audible alarm with vibration switched off does not vibrate`() {
        val required = RingFallbackPolicy.vibrationRequired(audioAvailable = true, vibrateSetting = false)

        assertThat(required).isFalse()
    }

    @Test
    fun `an audible alarm with vibration switched on vibrates`() {
        val required = RingFallbackPolicy.vibrationRequired(audioAvailable = true, vibrateSetting = true)

        assertThat(required).isTrue()
    }

    @Test
    fun `a silent alarm with vibration switched on vibrates`() {
        val required = RingFallbackPolicy.vibrationRequired(audioAvailable = false, vibrateSetting = true)

        assertThat(required).isTrue()
    }

    @Test
    fun `exact alarms give the alarm-clock slot`() {
        assertThat(SchedulingPolicy.modeFor(canScheduleExactAlarms = true))
            .isEqualTo(ScheduleMode.EXACT_ALARM_CLOCK)
    }

    @Test
    fun `without exact alarms the alarm still gets scheduled, inexactly`() {
        assertThat(SchedulingPolicy.modeFor(canScheduleExactAlarms = false))
            .isEqualTo(ScheduleMode.INEXACT_FALLBACK)
        // There is no third branch to fall into — "do not schedule" is not a mode.
        assertThat(ScheduleMode.entries).hasSize(2)
    }

    @Test
    fun `the vibration pattern is a loopable, non-empty pair of timings and amplitudes`() {
        val timings = AlarmVibrationPattern.TIMINGS
        val amplitudes = AlarmVibrationPattern.AMPLITUDES

        assertThat(timings.size).isEqualTo(amplitudes.size)
        assertThat(timings.size).isGreaterThan(0)
        assertThat(AlarmVibrationPattern.REPEAT_INDEX).isIn(timings.indices.toList())
        assertThat(timings.filter { it <= 0L }).isEmpty()
        assertThat(amplitudes.filterNot { it in 0..255 }).isEmpty()
        assertThat(amplitudes.filter { it > 0 }).isNotEmpty()
    }
}
