package de.jeanlucmakiola.clockula.data.timers

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.TimerDraft
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.runningTimer
import de.jeanlucmakiola.clockula.testing.runningTimerEntity
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class TimerMapperTest {

    @Test
    fun `a running row maps field by field`() {
        val timer = TimerMapper.toDomain(runningTimerEntity())

        assertThat(timer).isEqualTo(runningTimer())
    }

    @Test
    fun `a row round-trips through the domain model`() {
        val entity = runningTimerEntity()

        assertThat(TimerMapper.toEntity(TimerMapper.toDomain(entity))).isEqualTo(entity)
    }

    @Test
    fun `a timer round-trips through the entity`() {
        val timer = runningTimer()

        assertThat(TimerMapper.toDomain(TimerMapper.toEntity(timer))).isEqualTo(timer)
    }

    @Test
    fun `an unknown state degrades to idle`() {
        val entity = runningTimerEntity().copy(state = "SPINNING")

        val timer = TimerMapper.toDomain(entity)

        assertThat(timer.state).isEqualTo(TimerState.IDLE)
        assertThat(timer.remaining).isEqualTo(200.seconds)
    }

    @Test
    fun `an idle row has no anchors and its full remaining time`() {
        val entity = runningTimerEntity().copy(
            state = "IDLE",
            remainingMillis = 300_000L,
            startedAtElapsedRealtimeMillis = null,
            endsAtElapsedRealtimeMillis = null,
            endsAtWallClockMillis = null,
        )

        val timer = TimerMapper.toDomain(entity)

        assertThat(timer.startedAtElapsedRealtime).isNull()
        assertThat(timer.endsAtElapsedRealtime).isNull()
        assertThat(timer.endsAtWallClock).isNull()
        assertThat(timer.remaining).isEqualTo(timer.duration)
    }

    @Test
    fun `a negative duration is clamped to zero`() {
        val entity = runningTimerEntity().copy(durationMillis = -5L, remainingMillis = -5L)

        val timer = TimerMapper.toDomain(entity)

        assertThat(timer.duration).isEqualTo(Duration.ZERO)
        assertThat(timer.remaining).isEqualTo(Duration.ZERO)
    }

    @Test
    fun `a draft becomes a new idle row`() {
        val draft = TimerDraft(90.seconds, label = "Tea")

        val entity = TimerMapper.toEntity(draft, sortOrder = 2, now = T0)

        assertThat(entity).isEqualTo(
            TimerEntity(
                id = 0L,
                label = "Tea",
                durationMillis = 90_000L,
                state = "IDLE",
                remainingMillis = 90_000L,
                startedAtElapsedRealtimeMillis = null,
                endsAtElapsedRealtimeMillis = null,
                endsAtWallClockMillis = null,
                ringtoneUri = null,
                sortOrder = 2,
                createdAt = T0.toEpochMilliseconds(),
                updatedAt = T0.toEpochMilliseconds(),
            ),
        )
    }

    @Test
    fun `a transient row reads back as a transient timer`() {
        val timer = TimerMapper.toDomain(runningTimerEntity().copy(deleteAfterUse = true))

        assertThat(timer.deleteAfterUse).isTrue()
    }

    @Test
    fun `a transient timer writes the column back`() {
        val entity = TimerMapper.toEntity(runningTimer().copy(deleteAfterUse = true))

        assertThat(entity.deleteAfterUse).isTrue()
    }

    @Test
    fun `a draft carries the flag, and an ordinary draft does not`() {
        val flags = listOf(
            TimerMapper.toEntity(TimerDraft(90.seconds, deleteAfterUse = true), 0, T0).deleteAfterUse,
            TimerMapper.toEntity(TimerDraft(90.seconds), 0, T0).deleteAfterUse,
        )

        assertThat(flags).containsExactly(true, false).inOrder()
    }

}
