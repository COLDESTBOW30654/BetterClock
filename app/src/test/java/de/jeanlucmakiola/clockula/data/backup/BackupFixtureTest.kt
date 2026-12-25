package de.jeanlucmakiola.clockula.data.backup

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.backup.BackupContent
import de.jeanlucmakiola.clockula.domain.timer.TimerPresets
import de.jeanlucmakiola.floret.backup.BackupResult
import de.jeanlucmakiola.floret.prefs.ThemeMode
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.time.Duration.Companion.minutes

/**
 * Backups written by earlier builds still restore (#38). The v2 file is what
 * the codec wrote before it moved onto floret's envelope; the v1 file has the
 * shape of the first release's backups, with the since-retired timer length.
 */
class BackupFixtureTest {

    private fun fixture(name: String): String =
        requireNotNull(javaClass.classLoader.getResource("backup/$name")) { name }.readText()

    private fun decode(name: String): BackupContent =
        (BackupCodec.decode(fixture(name)) as BackupResult.Success).value

    @Test
    fun `a version 2 backup still restores`() {
        val content = decode("betterclock-backup-v2.json")

        assertThat(content.alarms).hasSize(3)
        assertThat(content.alarms[1].scheduledDate).isEqualTo(LocalDate.of(2026, 12, 24))
        assertThat(content.alarms[2].pause?.end).isEqualTo(LocalDate.of(2027, 1, 6))
        assertThat(content.timers.single().duration).isEqualTo(5.minutes)
        assertThat(content.worldClocks.single().zoneId).isEqualTo("Europe/Berlin")
        assertThat(content.settings.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(content.settings.bedtime?.reminderMinutes).isEqualTo(30)
    }

    @Test
    fun `re-encoding a restored version 2 backup upgrades cleanly to version 4`() {
        val decoded = decode("betterclock-backup-v2.json")
        val encoded = BackupCodec.encode(decoded)
        assertThat(encoded).contains("\"version\": 4")
        val roundTripped = (BackupCodec.decode(encoded) as BackupResult.Success).value
        assertThat(roundTripped.alarms).isEqualTo(decoded.alarms)
        assertThat(roundTripped.timers).isEqualTo(decoded.timers)
        assertThat(roundTripped.worldClocks).isEqualTo(decoded.worldClocks)
        assertThat(roundTripped.settings).isEqualTo(decoded.settings)
        assertThat(roundTripped.repeatTemplates).isEmpty()
        assertThat(roundTripped.holidayOverrides).isEmpty()
    }

    @Test
    fun `a version 1 backup still restores with the defaults it predates`() {
        val content = decode("betterclock-backup-v1.json")

        assertThat(content.alarms.map { it.time }).containsExactly(TimeOfDay(6, 45), TimeOfDay(9, 0)).inOrder()
        assertThat(content.alarms.all { it.scheduledDate == null && it.pause == null }).isTrue()
        assertThat(content.timers.single().label).isEqualTo("Tea")
        assertThat(content.settings.themeMode).isEqualTo(ThemeMode.BLACK)
        assertThat(content.settings.defaults.dismissChallenge).isEqualTo(DismissChallenge.MATH)
        // No timer vibration of its own yet: the alarms' default carries over.
        assertThat(content.settings.defaults.timerVibrate).isFalse()
        assertThat(content.settings.timerPresets).isEqualTo(TimerPresets.BUILT_IN)
        assertThat(content.settings.bedtime).isNull()
    }

    @Test
    fun `the file still has floret's envelope`() {
        val format = de.jeanlucmakiola.floret.backup.BackupFormat(BACKUP_FORMAT, BACKUP_VERSION, BACKUP_MIN_VERSION)

        val document = format.decode(fixture("betterclock-backup-v2.json")) as BackupResult.Success

        assertThat(document.value.exportedAtMillis).isEqualTo(1_700_000_000_000L)
        assertThat(document.value.body.keys).containsExactly("alarms", "timers", "worldClocks", "settings")
    }

    @Test
    fun `a backup re-saved with a byte-order mark still restores`() {
        val decoded = BackupCodec.decode("\uFEFF" + fixture("betterclock-backup-v1.json"))

        assertThat(decoded).isInstanceOf(BackupResult.Success::class.java)
    }
}
