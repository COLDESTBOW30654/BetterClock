package de.jeanlucmakiola.clockula.ui.settings

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.backup.BackupFiles
import de.jeanlucmakiola.clockula.backup.BackupTooLargeException
import de.jeanlucmakiola.clockula.data.backup.BackupCodec
import de.jeanlucmakiola.floret.backup.BackupProblem
import de.jeanlucmakiola.clockula.testing.MainDispatcherExtension
import de.jeanlucmakiola.clockula.testing.backupHarness
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class BackupViewModelTest {

    @JvmField
    @RegisterExtension
    val main = MainDispatcherExtension()

    @Test
    fun `a thrown export failure reports an error and clears busy`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = backupHarness(tempDir)
        val files = object : BackupFiles {
            override suspend fun write(treeUri: String, content: String): Result<Unit> =
                throw IllegalStateException("provider unavailable")

            override suspend fun read(documentUri: String): Result<String> = error("unused")
        }
        val viewModel = BackupViewModel(harness.backupEngine, files)

        viewModel.onExportFolderPicked("content://folder")

        assertThat(viewModel.events.first()).isEqualTo(BackupEvent.ExportFailed)
        assertThat(viewModel.busy.value).isFalse()
    }

    @Test
    fun `a failed restore reports an error and clears busy`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = backupHarness(tempDir)
        val json = BackupCodec.encode(harness.backupEngine.export())
        harness.backupDao.failureBeforeReplace = IllegalStateException("database unavailable")
        val files = object : BackupFiles {
            override suspend fun write(treeUri: String, content: String): Result<Unit> = error("unused")

            override suspend fun read(documentUri: String): Result<String> = Result.success(json)
        }
        val viewModel = BackupViewModel(harness.backupEngine, files)

        viewModel.onImportFilePicked("content://backup")

        assertThat(viewModel.events.first()).isEqualTo(BackupEvent.ImportFailed(BackupProblem.NOT_APPLIED))
        assertThat(viewModel.busy.value).isFalse()
    }

    @Test
    fun `an oversized file is reported as too large`(@TempDir tempDir: Path) = runTest(main.dispatcher) {
        val harness = backupHarness(tempDir)
        val files = object : BackupFiles {
            override suspend fun write(treeUri: String, content: String): Result<Unit> = error("unused")

            override suspend fun read(documentUri: String): Result<String> = Result.failure(BackupTooLargeException())
        }
        val viewModel = BackupViewModel(harness.backupEngine, files)

        viewModel.onImportFilePicked("content://backup")

        assertThat(viewModel.events.first()).isEqualTo(BackupEvent.ImportFailed(BackupProblem.TOO_LARGE))
    }
}
