package de.jeanlucmakiola.clockula.domain.selfcheck

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import kotlin.time.Instant

/** `docs/PLAN.md` §4's rule table, each rule exercised in isolation. */
class SelfCheckTest {

    private val allClear = DeviceState(
        sdkInt = 34,
        canScheduleExactAlarms = true,
        notificationsEnabled = true,
        alarmChannelBlocked = false,
        canUseFullScreenIntent = true,
        ignoringBatteryOptimizations = true,
        backgroundRestricted = false,
        interruptionFilter = INTERRUPTION_FILTER_ALL,
        alarmStreamVolume = 5,
        alarmStreamMaxVolume = 7,
        manufacturer = "Google",
        ownPackageName = OWN_PACKAGE,
        systemNextAlarm = null,
        systemNextAlarmOwnerPackage = null,
        expectedNextFire = null,
    )

    private fun results(state: DeviceState) = SelfCheck.evaluate(state)

    private fun resultFor(state: DeviceState, id: SelfCheckId) =
        results(state).first { it.id == id }

    @Test
    fun `every row is OK when nothing is wrong`() {
        assertThat(results(allClear).map { it.status }).containsNoneIn(listOf(CheckStatus.WARN, CheckStatus.PROBLEM))
    }

    @Test
    fun `exact alarm denied is a problem with a fix on API 31+`() {
        val state = allClear.copy(sdkInt = 33, canScheduleExactAlarms = false)
        val result = resultFor(state, SelfCheckId.EXACT_ALARM)

        assertThat(result.status).isEqualTo(CheckStatus.PROBLEM)
        assertThat(result.fix).isEqualTo(SelfCheckFix.OpenExactAlarmSettings)
    }

    @Test
    fun `exact alarm has nothing to check below API 31`() {
        val state = allClear.copy(sdkInt = 30, canScheduleExactAlarms = false)

        assertThat(results(state).map { it.id }).doesNotContain(SelfCheckId.EXACT_ALARM)
    }

    @Test
    fun `notifications off is a warning, not a problem`() {
        val result = resultFor(allClear.copy(notificationsEnabled = false), SelfCheckId.NOTIFICATIONS)

        assertThat(result.status).isEqualTo(CheckStatus.WARN)
        assertThat(result.fix).isEqualTo(SelfCheckFix.OpenAppNotificationSettings)
    }

    @Test
    fun `a blocked alarm channel is a warning`() {
        val result = resultFor(allClear.copy(alarmChannelBlocked = true), SelfCheckId.ALARM_CHANNEL)

        assertThat(result.status).isEqualTo(CheckStatus.WARN)
        assertThat(result.fix).isEqualTo(SelfCheckFix.OpenAlarmChannelSettings)
    }

    @Test
    fun `full-screen intent denied degrades to a warning, never a failure`() {
        val state = allClear.copy(sdkInt = 34, canUseFullScreenIntent = false)
        val result = resultFor(state, SelfCheckId.FULL_SCREEN_INTENT)

        assertThat(result.status).isEqualTo(CheckStatus.WARN)
        assertThat(result.fix).isEqualTo(SelfCheckFix.OpenFullScreenIntentSettings)
    }

    @Test
    fun `full-screen intent has nothing to check below API 34`() {
        val state = allClear.copy(sdkInt = 33, canUseFullScreenIntent = false)

        assertThat(results(state).map { it.id }).doesNotContain(SelfCheckId.FULL_SCREEN_INTENT)
    }

    @Test
    fun `battery optimisation not exempt is a warning — setAlarmClock is already doze-exempt`() {
        val result = resultFor(allClear.copy(ignoringBatteryOptimizations = false), SelfCheckId.BATTERY_OPTIMIZATION)

        assertThat(result.status).isEqualTo(CheckStatus.WARN)
        assertThat(result.fix).isEqualTo(SelfCheckFix.OpenBatteryOptimizationSettings)
    }

    @Test
    fun `background restriction is a problem`() {
        val result = resultFor(allClear.copy(backgroundRestricted = true), SelfCheckId.BACKGROUND_RESTRICTED)

        assertThat(result.status).isEqualTo(CheckStatus.PROBLEM)
        assertThat(result.fix).isEqualTo(SelfCheckFix.OpenAppDetailsSettings)
    }

    @Test
    fun `total silence DND is a problem`() {
        val result = resultFor(allClear.copy(interruptionFilter = INTERRUPTION_FILTER_NONE), SelfCheckId.DND)

        assertThat(result.status).isEqualTo(CheckStatus.PROBLEM)
        assertThat(result.fix).isEqualTo(SelfCheckFix.OpenZenSettings)
    }

    @Test
    fun `priority and alarms-only DND modes do not block alarms`() {
        val priority = resultFor(allClear.copy(interruptionFilter = 2), SelfCheckId.DND)
        val alarmsOnly = resultFor(allClear.copy(interruptionFilter = 4), SelfCheckId.DND)

        assertThat(priority.status).isEqualTo(CheckStatus.OK)
        assertThat(alarmsOnly.status).isEqualTo(CheckStatus.OK)
    }

    @Test
    fun `zero alarm volume is a problem`() {
        val result = resultFor(allClear.copy(alarmStreamVolume = 0), SelfCheckId.ALARM_VOLUME)

        assertThat(result.status).isEqualTo(CheckStatus.PROBLEM)
        assertThat(result.fix).isEqualTo(SelfCheckFix.OpenSoundSettings)
    }

    @Test
    fun `a known aggressive OEM is an informational warning`() {
        val result = resultFor(allClear.copy(manufacturer = "Xiaomi"), SelfCheckId.OEM_KILLER)

        assertThat(result.status).isEqualTo(CheckStatus.WARN)
        assertThat(result.fix).isEqualTo(SelfCheckFix.OpenOemKillerPage("xiaomi"))
    }

    @Test
    fun `an unlisted manufacturer has no OEM row at all`() {
        assertThat(results(allClear.copy(manufacturer = "Google")).map { it.id })
            .doesNotContain(SelfCheckId.OEM_KILLER)
    }

    @Test
    fun `no alarm scheduled anywhere is fine`() {
        val result = resultFor(allClear, SelfCheckId.NEXT_ALARM)

        assertThat(result.status).isEqualTo(CheckStatus.OK)
    }

    @Test
    fun `the system's next alarm matching what Clockula expected is fine`() {
        val at = Instant.fromEpochMilliseconds(1_000_000)
        val state = allClear.copy(
            expectedNextFire = at,
            systemNextAlarm = at,
            systemNextAlarmOwnerPackage = OWN_PACKAGE,
        )

        assertThat(resultFor(state, SelfCheckId.NEXT_ALARM).status).isEqualTo(CheckStatus.OK)
    }

    @Test
    fun `an unknown owner is given the benefit of the doubt when the time matches`() {
        val at = Instant.fromEpochMilliseconds(1_000_000)
        val state = allClear.copy(expectedNextFire = at, systemNextAlarm = at, systemNextAlarmOwnerPackage = null)

        assertThat(resultFor(state, SelfCheckId.NEXT_ALARM).status).isEqualTo(CheckStatus.OK)
    }

    @Test
    fun `nothing registered with the system when Clockula expected a fire is a problem`() {
        val state = allClear.copy(
            expectedNextFire = Instant.fromEpochMilliseconds(1_000_000),
            systemNextAlarm = null,
        )

        val result = resultFor(state, SelfCheckId.NEXT_ALARM)
        assertThat(result.status).isEqualTo(CheckStatus.PROBLEM)
        assertThat(result.fix).isEqualTo(SelfCheckFix.OpenAppDetailsSettings)
    }

    @Test
    fun `a mismatched system fire time is a problem`() {
        val state = allClear.copy(
            expectedNextFire = Instant.fromEpochMilliseconds(1_000_000),
            systemNextAlarm = Instant.fromEpochMilliseconds(2_000_000),
            systemNextAlarmOwnerPackage = OWN_PACKAGE,
        )

        assertThat(resultFor(state, SelfCheckId.NEXT_ALARM).status).isEqualTo(CheckStatus.PROBLEM)
    }

    @Test
    fun `another app's alarm before Clockula's is fine, since it hides ours`() {
        val state = allClear.copy(
            expectedNextFire = Instant.fromEpochMilliseconds(2_000_000),
            systemNextAlarm = Instant.fromEpochMilliseconds(1_000_000),
            systemNextAlarmOwnerPackage = "com.other.clock",
        )

        assertThat(resultFor(state, SelfCheckId.NEXT_ALARM).status).isEqualTo(CheckStatus.OK)
    }

    @Test
    fun `another app's alarm at the same instant as Clockula's is fine`() {
        val at = Instant.fromEpochMilliseconds(1_000_000)
        val state = allClear.copy(
            expectedNextFire = at,
            systemNextAlarm = at,
            systemNextAlarmOwnerPackage = "com.other.clock",
        )

        assertThat(resultFor(state, SelfCheckId.NEXT_ALARM).status).isEqualTo(CheckStatus.OK)
    }

    @Test
    fun `another app's alarm after Clockula's means ours is missing`() {
        val state = allClear.copy(
            expectedNextFire = Instant.fromEpochMilliseconds(1_000_000),
            systemNextAlarm = Instant.fromEpochMilliseconds(2_000_000),
            systemNextAlarmOwnerPackage = "com.other.clock",
        )

        assertThat(resultFor(state, SelfCheckId.NEXT_ALARM).status).isEqualTo(CheckStatus.PROBLEM)
    }

    @Test
    fun `our own registration earlier than expected is a problem`() {
        val state = allClear.copy(
            expectedNextFire = Instant.fromEpochMilliseconds(2_000_000),
            systemNextAlarm = Instant.fromEpochMilliseconds(1_000_000),
            systemNextAlarmOwnerPackage = OWN_PACKAGE,
        )

        assertThat(resultFor(state, SelfCheckId.NEXT_ALARM).status).isEqualTo(CheckStatus.PROBLEM)
    }

    private companion object {
        const val OWN_PACKAGE = "de.jeanlucmakiola.clockula"
        const val INTERRUPTION_FILTER_ALL = 1
        const val INTERRUPTION_FILTER_NONE = 3
    }
}
