package de.jeanlucmakiola.clockula.domain

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.testing.T0
import org.junit.jupiter.api.Test

/**
 * Per-alarm settings are nullable *overrides*: null means "inherit the app
 * default", so changing a default later reaches every alarm the user never
 * customised.
 */
class AlarmSettingsTest {

    private val defaults = ClockDefaults(
        snoozeMinutes = 7,
        snoozeLimit = 2,
        vibrate = false,
        volumeRampSeconds = 30,
        alarmRingtoneUri = "content://default",
        dismissChallenge = DismissChallenge.HOLD,
    )

    private fun alarm(
        ringtoneUri: String? = null,
        vibrate: Boolean? = null,
        snoozeMinutes: Int? = null,
        snoozeLimit: Int? = null,
        volumeRampSeconds: Int? = null,
        dismissChallenge: DismissChallenge? = null,
    ) = Alarm(
        id = 1L,
        time = TimeOfDay(7, 0),
        label = "",
        enabled = true,
        repeatDays = RepeatDays.NONE,
        skipNextOccurrence = false,
        ringtoneUri = ringtoneUri,
        vibrate = vibrate,
        snoozeMinutes = snoozeMinutes,
        snoozeLimit = snoozeLimit,
        volumeRampSeconds = volumeRampSeconds,
        dismissChallenge = dismissChallenge,
        createdAt = T0,
        updatedAt = T0,
        deleteAfterUse = false,
    )

    @Test
    fun `an alarm with no overrides inherits every default`() {
        val settings = alarm().resolveSettings(defaults)

        assertThat(settings).isEqualTo(
            AlarmSettings(
                ringtoneUri = "content://default",
                vibrate = false,
                snoozeMinutes = 7,
                snoozeLimit = 2,
                volumeRampSeconds = 30,
                dismissChallenge = DismissChallenge.HOLD,
            ),
        )
    }

    @Test
    fun `each override wins over its default`() {
        val alarm = alarm(
            ringtoneUri = "content://mine",
            vibrate = true,
            snoozeMinutes = 1,
            snoozeLimit = 9,
            volumeRampSeconds = 0,
            dismissChallenge = DismissChallenge.MATH,
        )

        val settings = alarm.resolveSettings(defaults)

        assertThat(settings).isEqualTo(
            AlarmSettings(
                ringtoneUri = "content://mine",
                vibrate = true,
                snoozeMinutes = 1,
                snoozeLimit = 9,
                volumeRampSeconds = 0,
                dismissChallenge = DismissChallenge.MATH,
            ),
        )
    }

    @Test
    fun `a null ringtone over a null default stays null`() {
        val settings = alarm(ringtoneUri = null).resolveSettings(ClockDefaults())

        assertThat(settings.ringtoneUri).isNull()
    }

    @Test
    fun `a false vibrate override is not treated as absent`() {
        val settings = alarm(vibrate = false).resolveSettings(ClockDefaults(vibrate = true))

        assertThat(settings.vibrate).isFalse()
    }
}
