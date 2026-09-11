package de.jeanlucmakiola.clockula.data.alarms

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.alarm.AlarmRingState
import org.junit.jupiter.api.Test
import kotlin.time.Instant

/** Entity ↔ domain for the v2 ring-state table. A read must degrade, never throw. */
class AlarmStateMapperTest {

    private fun fullEntity() = AlarmStateEntity(
        alarmId = 42L,
        snoozedUntil = 1_700_000_100_000L,
        snoozeCount = 2,
        ringingSince = 1_700_000_200_000L,
        handledOccurrence = 1_700_000_300_000L,
        skippedOccurrence = 1_700_000_400_000L,
    )

    @Test
    fun `every column lands on the field that belongs to it`() {
        val state = AlarmStateMapper.toDomain(fullEntity())

        assertThat(state).isEqualTo(
            AlarmRingState(
                alarmId = 42L,
                snoozedUntil = Instant.fromEpochMilliseconds(1_700_000_100_000L),
                snoozeCount = 2,
                ringingSince = Instant.fromEpochMilliseconds(1_700_000_200_000L),
                handledOccurrence = Instant.fromEpochMilliseconds(1_700_000_300_000L),
                skippedOccurrence = Instant.fromEpochMilliseconds(1_700_000_400_000L),
            ),
        )
    }

    @Test
    fun `domain to entity and back is the same value`() {
        val state = AlarmStateMapper.toDomain(fullEntity())

        assertThat(AlarmStateMapper.toDomain(AlarmStateMapper.toEntity(state))).isEqualTo(state)
    }

    @Test
    fun `a negative stored snooze count reads back as none`() {
        val degraded = AlarmStateMapper.toDomain(fullEntity().copy(snoozeCount = -3))

        assertThat(degraded.snoozeCount).isEqualTo(0)
        // An implausibly high count is not a user-facing setting, so it is left alone.
        assertThat(AlarmStateMapper.toDomain(fullEntity().copy(snoozeCount = 900)).snoozeCount)
            .isEqualTo(900)
    }

    @Test
    fun `an absent column and an epoch-zero one are different facts`() {
        val absent = AlarmStateMapper.toDomain(fullEntity().copy(snoozedUntil = null))
        val epochZero = AlarmStateMapper.toDomain(fullEntity().copy(snoozedUntil = 0L))

        assertThat(absent.snoozedUntil).isNull()
        assertThat(epochZero.snoozedUntil).isEqualTo(Instant.fromEpochMilliseconds(0L))
    }

    @Test
    fun `the initial record is all absences and no snoozes`() {
        val initial = AlarmRingState.initial(42L)

        assertThat(initial).isEqualTo(AlarmRingState(alarmId = 42L))
        assertThat(
            listOf(
                initial.snoozedUntil,
                initial.ringingSince,
                initial.handledOccurrence,
                initial.skippedOccurrence,
            ),
        ).containsExactly(null, null, null, null)
        assertThat(initial.snoozeCount).isEqualTo(0)
    }

    @Test
    fun `the initial record maps to a row of nulls`() {
        val entity = AlarmStateMapper.toEntity(AlarmRingState.initial(42L))

        assertThat(entity).isEqualTo(
            AlarmStateEntity(
                alarmId = 42L,
                snoozedUntil = null,
                snoozeCount = 0,
                ringingSince = null,
                handledOccurrence = null,
                skippedOccurrence = null,
            ),
        )
    }

    @Test
    fun `no combination of null columns makes the mapper throw`() {
        val combinations = (0 until 32).map { bits ->
            fullEntity().copy(
                snoozedUntil = fullEntity().snoozedUntil.takeIf { bits and 1 == 0 },
                ringingSince = fullEntity().ringingSince.takeIf { bits and 2 == 0 },
                handledOccurrence = fullEntity().handledOccurrence.takeIf { bits and 4 == 0 },
                skippedOccurrence = fullEntity().skippedOccurrence.takeIf { bits and 8 == 0 },
                snoozeCount = if (bits and 16 == 0) 2 else -1,
            )
        }

        val mapped = AlarmStateMapper.toDomain(combinations)

        assertThat(mapped).hasSize(32)
    }
}
