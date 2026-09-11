package de.jeanlucmakiola.clockula.data.alarms

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.alarm.AlarmRingState
import de.jeanlucmakiola.clockula.testing.FakeAlarmDao
import de.jeanlucmakiola.clockula.testing.FakeAlarmStateDao
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.fullAlarmEntity
import de.jeanlucmakiola.clockula.testing.ringState
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.time.Duration.Companion.minutes

/** The ring-state table as the engine sees it: a missing row is a fact, not an error. */
class AlarmStateRepositoryTest {

    private val alarmDao = FakeAlarmDao()
    private val dao = FakeAlarmStateDao(alarms = alarmDao)
    private val repository = AlarmStateRepositoryImpl(dao)

    private suspend fun givenAlarm(id: Long): Long = alarmDao.insert(fullAlarmEntity().copy(id = id))

    @Test
    fun `an alarm with no row reads back as the initial record, writing nothing`() = runTest {
        givenAlarm(1L)

        val state = repository.state(1L)

        assertThat(state).isEqualTo(AlarmRingState.initial(1L))
        assertThat(dao.writes).isEqualTo(0)
    }

    @Test
    fun `a saved state reads back`() = runTest {
        givenAlarm(1L)
        val state = ringState(alarmId = 1L, snoozedUntil = T0 + 10.minutes, snoozeCount = 1)

        repository.save(state)

        assertThat(repository.state(1L)).isEqualTo(state)
    }

    @Test
    fun `saving twice replaces the row rather than adding one`() = runTest {
        givenAlarm(1L)
        repository.save(ringState(alarmId = 1L, snoozeCount = 1))

        repository.save(ringState(alarmId = 1L, snoozeCount = 2))

        assertThat(dao.stored).hasSize(1)
        assertThat(repository.state(1L).snoozeCount).isEqualTo(2)
    }

    @Test
    fun `states re-emits after a save`() = runTest {
        givenAlarm(1L)

        repository.states().test {
            assertThat(awaitItem()).isEmpty()

            repository.save(ringState(alarmId = 1L, snoozeCount = 1))

            assertThat(awaitItem()).containsExactly(ringState(alarmId = 1L, snoozeCount = 1))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `ringing finds the ringing row and is null when there is none`() = runTest {
        givenAlarm(1L)
        assertThat(repository.ringing()).isNull()

        repository.save(ringState(alarmId = 1L, ringingSince = T0))

        assertThat(repository.ringing()?.alarmId).isEqualTo(1L)
    }

    @Test
    fun `two ringing rows resolve to the one that started later`() = runTest {
        givenAlarm(1L)
        givenAlarm(2L)
        repository.save(ringState(alarmId = 1L, ringingSince = T0))
        repository.save(ringState(alarmId = 2L, ringingSince = T0 + 1.minutes))

        val ringing = repository.ringing()

        assertThat(ringing?.alarmId).isEqualTo(2L)
    }

    @Test
    fun `ring state for an alarm that no longer exists is refused by the foreign key`() = runTest {
        assertThrows<IllegalStateException> { repository.save(ringState(alarmId = 404L)) }
    }
}
