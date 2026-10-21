package de.jeanlucmakiola.clockula.domain.alarm

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.AlarmSettings
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import org.junit.jupiter.api.Test
import kotlin.time.Instant

/**
 * A volume key is pressed blind, so what is asserted over the whole table is
 * that it never dismisses past a challenge and never asks for a snooze that
 * would be refused (and so turned into a dismissal).
 */
class VolumeButtonPolicyTest {

    private val everyCase: List<Triple<VolumeButtonAction, Boolean, DismissChallenge>> =
        VolumeButtonAction.entries.flatMap { action ->
            listOf(true, false).flatMap { canSnooze ->
                DismissChallenge.entries.map { challenge -> Triple(action, canSnooze, challenge) }
            }
        }

    @Test
    fun `change the volume leaves every key to the system`() {
        for (canSnooze in listOf(true, false)) {
            for (challenge in DismissChallenge.entries) {
                assertThat(VolumeButtonPolicy.effect(VolumeButtonAction.CONTROL_VOLUME, canSnooze, challenge))
                    .isEqualTo(VolumeKeyEffect.PASS_THROUGH)
            }
        }
    }

    @Test
    fun `do nothing swallows the key whatever the alarm`() {
        for (canSnooze in listOf(true, false)) {
            for (challenge in DismissChallenge.entries) {
                assertThat(VolumeButtonPolicy.effect(VolumeButtonAction.NOTHING, canSnooze, challenge))
                    .isEqualTo(VolumeKeyEffect.IGNORE)
            }
        }
    }

    @Test
    fun `snooze snoozes while snoozes are left`() {
        assertThat(VolumeButtonPolicy.effect(VolumeButtonAction.SNOOZE, canSnooze = true, DismissChallenge.MATH))
            .isEqualTo(VolumeKeyEffect.SNOOZE)
    }

    @Test
    fun `snooze with none left goes back to changing the volume`() {
        assertThat(VolumeButtonPolicy.effect(VolumeButtonAction.SNOOZE, canSnooze = false, DismissChallenge.NONE))
            .isEqualTo(VolumeKeyEffect.PASS_THROUGH)
    }

    @Test
    fun `dismiss dismisses an alarm without a challenge`() {
        assertThat(VolumeButtonPolicy.effect(VolumeButtonAction.DISMISS, canSnooze = false, DismissChallenge.NONE))
            .isEqualTo(VolumeKeyEffect.DISMISS)
    }

    @Test
    fun `dismiss snoozes an alarm with a challenge instead`() {
        assertThat(VolumeButtonPolicy.effect(VolumeButtonAction.DISMISS, canSnooze = true, DismissChallenge.HOLD))
            .isEqualTo(VolumeKeyEffect.SNOOZE)
    }

    @Test
    fun `dismiss goes back to changing the volume when a challenge stands and no snoozes are left`() {
        assertThat(VolumeButtonPolicy.effect(VolumeButtonAction.DISMISS, canSnooze = false, DismissChallenge.MATH))
            .isEqualTo(VolumeKeyEffect.PASS_THROUGH)
    }

    @Test
    fun `a key never dismisses past a challenge`() {
        for ((action, canSnooze, challenge) in everyCase) {
            if (challenge == DismissChallenge.NONE) continue
            assertThat(VolumeButtonPolicy.effect(action, canSnooze, challenge))
                .isNotEqualTo(VolumeKeyEffect.DISMISS)
        }
    }

    @Test
    fun `a key never snoozes an alarm with no snoozes left`() {
        for ((action, canSnooze, challenge) in everyCase) {
            if (canSnooze) continue
            assertThat(VolumeButtonPolicy.effect(action, canSnooze, challenge))
                .isNotEqualTo(VolumeKeyEffect.SNOOZE)
        }
    }

    @Test
    fun `the session form reads the setting, the snooze budget and the challenge`() {
        val session = RingSession(
            alarm = Alarm(
                id = 1L,
                time = TimeOfDay(7, 0),
                label = "",
                enabled = true,
                repeatDays = RepeatDays.NONE,
                skipNextOccurrence = false,
                ringtoneUri = null,
                vibrate = null,
                snoozeMinutes = null,
                snoozeLimit = null,
                volumeRampSeconds = null,
                dismissChallenge = null,
                createdAt = Instant.fromEpochMilliseconds(0L),
                updatedAt = Instant.fromEpochMilliseconds(0L),
                deleteAfterUse = false,
            ),
            settings = AlarmSettings(
                ringtoneUri = null,
                vibrate = true,
                snoozeMinutes = 10,
                snoozeLimit = 3,
                volumeRampSeconds = 15,
                dismissChallenge = DismissChallenge.MATH,
            ),
            startedAt = Instant.fromEpochMilliseconds(0L),
            canSnooze = true,
            volumeButtons = VolumeButtonAction.DISMISS,
        )

        assertThat(VolumeButtonPolicy.effect(session)).isEqualTo(VolumeKeyEffect.SNOOZE)
        assertThat(VolumeButtonPolicy.effect(session.copy(canSnooze = false)))
            .isEqualTo(VolumeKeyEffect.PASS_THROUGH)
        assertThat(VolumeButtonPolicy.effect(session.copy(volumeButtons = VolumeButtonAction.CONTROL_VOLUME)))
            .isEqualTo(VolumeKeyEffect.PASS_THROUGH)
    }
}
