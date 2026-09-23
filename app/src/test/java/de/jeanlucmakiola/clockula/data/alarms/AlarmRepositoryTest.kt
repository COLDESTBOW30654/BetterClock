package de.jeanlucmakiola.clockula.data.alarms

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.AlarmDraft
import de.jeanlucmakiola.clockula.domain.Ringtones
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.testing.FakeAlarmDao
import de.jeanlucmakiola.clockula.testing.FakeWallClock
import de.jeanlucmakiola.clockula.testing.T0
import de.jeanlucmakiola.clockula.testing.fullAlarmEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * An alarm *record* follows the wall clock — its timestamps are calendar facts,
 * unlike a running timer's anchors.
 */
class AlarmRepositoryTest {

    private val wallClock = FakeWallClock(T0)

    private fun repository(dao: FakeAlarmDao) = AlarmRepositoryImpl(dao, wallClock)

    @Test
    fun `an empty store emits an empty list rather than nothing`() = runTest {
        val repository = repository(FakeAlarmDao())

        repository.alarms().test {
            assertThat(awaitItem()).isEmpty()
            cancel()
        }
    }

    @Test
    fun `stored alarms come back as domain models in the dao's order`() = runTest {
        val dao = FakeAlarmDao(
            listOf(
                fullAlarmEntity().copy(id = 1L, hour = 9, minute = 0),
                fullAlarmEntity().copy(id = 2L, hour = 6, minute = 30),
            ),
        )

        val alarms = repository(dao).alarms().first()

        assertThat(alarms.map { it.id }).containsExactly(2L, 1L).inOrder()
    }

    @Test
    fun `creating an alarm re-emits the list`() = runTest {
        val repository = repository(FakeAlarmDao())

        repository.alarms().test {
            assertThat(awaitItem()).isEmpty()

            repository.create(AlarmDraft(TimeOfDay(7, 0)))

            assertThat(awaitItem().map { it.time }).containsExactly(TimeOfDay(7, 0))
            cancel()
        }
    }

    @Test
    fun `creating stamps both timestamps from the wall clock and returns the new id`() = runTest {
        val dao = FakeAlarmDao()
        val repository = repository(dao)

        val id = repository.create(AlarmDraft(TimeOfDay(7, 0)))

        val stored = repository.find(id)!!
        assertThat(dao.stored.map { it.id }).containsExactly(id)
        assertThat(stored.createdAt).isEqualTo(T0)
        assertThat(stored.updatedAt).isEqualTo(T0)
    }

    @Test
    fun `updating moves updatedAt on the wall clock and leaves createdAt alone`() = runTest {
        val repository = repository(FakeAlarmDao())
        val id = repository.create(AlarmDraft(TimeOfDay(7, 0)))
        val original = repository.find(id)!!

        wallClock.advance(1.hours)
        repository.update(original.copy(label = "Gym"))

        val updated = repository.find(id)!!
        assertThat(updated.updatedAt).isEqualTo(T0 + 1.hours)
        assertThat(updated.createdAt).isEqualTo(T0)
    }

    @Test
    fun `disabling an alarm touches only that flag and the timestamp`() = runTest {
        val repository = repository(FakeAlarmDao())
        val id = repository.create(AlarmDraft(TimeOfDay(7, 0)))
        val original = repository.find(id)!!

        wallClock.advance(5.minutes)
        repository.setEnabled(id, false)

        assertThat(repository.find(id))
            .isEqualTo(original.copy(enabled = false, updatedAt = T0 + 5.minutes))
    }

    @Test
    fun `skipping the next occurrence flips only that flag and the timestamp`() = runTest {
        val repository = repository(FakeAlarmDao())
        val id = repository.create(AlarmDraft(TimeOfDay(7, 0)))
        val original = repository.find(id)!!

        wallClock.advance(5.minutes)
        repository.setSkipNextOccurrence(id, true)

        assertThat(repository.find(id))
            .isEqualTo(original.copy(skipNextOccurrence = true, updatedAt = T0 + 5.minutes))
    }

    @Test
    fun `deleting re-emits the list without the alarm`() = runTest {
        val repository = repository(FakeAlarmDao())
        val first = repository.create(AlarmDraft(TimeOfDay(6, 0)))
        val second = repository.create(AlarmDraft(TimeOfDay(7, 0)))

        repository.delete(first)

        assertThat(repository.alarms().first().map { it.id }).containsExactly(second)
    }

    @Test
    fun `finding a missing id returns null`() = runTest {
        val repository = repository(FakeAlarmDao())

        assertThat(repository.find(999L)).isNull()
    }

    @Test
    fun `enabledAlarms returns only the enabled ones`() = runTest {
        val repository = repository(FakeAlarmDao())
        val first = repository.create(AlarmDraft(TimeOfDay(6, 0)))
        val second = repository.create(AlarmDraft(TimeOfDay(7, 0)))
        val third = repository.create(AlarmDraft(TimeOfDay(8, 0)))
        repository.setEnabled(second, false)

        val enabled = repository.enabledAlarms()

        assertThat(enabled.map { it.id }).containsExactly(first, third).inOrder()
    }

    @Test
    fun `following one alarm emits null until that row exists`() = runTest {
        val dao = FakeAlarmDao(nextId = 7L)
        val repository = repository(dao)

        repository.alarm(7L).test {
            assertThat(awaitItem()).isNull()

            repository.create(AlarmDraft(TimeOfDay(7, 0)))

            assertThat(awaitItem()!!.id).isEqualTo(7L)
            cancel()
        }
    }
    // --- M5: the transactional read-modify-write (D25) ---

    @Test
    fun `editing changes the one field the transform touched`() = runTest {
        val repository = repository(FakeAlarmDao())
        val id = repository.create(AlarmDraft(TimeOfDay(7, 0)))
        val original = repository.find(id)!!

        repository.edit(id) { it.copy(label = "Gym") }

        assertThat(repository.find(id)).isEqualTo(original.copy(label = "Gym"))
    }

    @Test
    fun `editing stamps the wall clock's current value`() = runTest {
        val repository = repository(FakeAlarmDao())
        val id = repository.create(AlarmDraft(TimeOfDay(7, 0)))

        wallClock.advance(5.minutes)
        repository.edit(id) { it.copy(label = "Gym") }

        assertThat(repository.find(id)!!.updatedAt).isEqualTo(T0 + 5.minutes)
    }

    @Test
    fun `editing an id no alarm has writes nothing and throws nothing`() = runTest {
        val dao = FakeAlarmDao()
        val repository = repository(dao)
        repository.create(AlarmDraft(TimeOfDay(7, 0)))
        val before = dao.stored

        repository.edit(999L) { it.copy(label = "Gym") }

        assertThat(dao.stored).isEqualTo(before)
    }

    @Test
    fun `a transform cannot move a row to another id`() = runTest {
        val repository = repository(FakeAlarmDao())
        val id = repository.create(AlarmDraft(TimeOfDay(7, 0)))

        repository.edit(id) { it.copy(id = id + 100L, label = "Gym") }

        assertThat(repository.find(id)!!.label).isEqualTo("Gym")
    }

    @Test
    fun `two edits to different fields both survive`() = runTest {
        val repository = repository(FakeAlarmDao())
        val id = repository.create(AlarmDraft(TimeOfDay(7, 0)))

        repository.edit(id) { it.copy(snoozeLimit = 1) }
        repository.edit(id) { it.copy(time = TimeOfDay(6, 45)) }

        val alarm = repository.find(id)!!
        assertThat(alarm.snoozeLimit to alarm.time).isEqualTo(1 to TimeOfDay(6, 45))
    }

    @Test
    fun `the silent sentinel survives a create and an edit`() = runTest {
        val repository = repository(FakeAlarmDao())
        val id = repository.create(AlarmDraft(TimeOfDay(7, 0), ringtoneUri = Ringtones.SILENT_URI))

        repository.edit(id) { it.copy(label = "Gym") }

        assertThat(repository.find(id)!!.ringtoneUri).isEqualTo(Ringtones.SILENT_URI)
    }

    @Test
    fun `a transient draft is stored and read back as transient`() = runTest {
        val repository = repository(FakeAlarmDao())

        val id = repository.create(AlarmDraft(TimeOfDay(7, 0), deleteAfterUse = true))

        assertThat(repository.find(id)!!.deleteAfterUse).isTrue()
    }

    @Test
    fun `editing an alarm leaves the transient flag alone`() = runTest {
        val repository = repository(FakeAlarmDao())
        val id = repository.create(AlarmDraft(TimeOfDay(7, 0), deleteAfterUse = true))

        repository.edit(id) { it.copy(label = "x") }

        assertThat(repository.find(id)!!.deleteAfterUse).isTrue()
    }

}
