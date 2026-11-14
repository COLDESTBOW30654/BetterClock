package de.jeanlucmakiola.clockula.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.backup.BackupEngine
import de.jeanlucmakiola.clockula.backup.BackupFiles
import de.jeanlucmakiola.clockula.data.backup.BackupCodec
import de.jeanlucmakiola.floret.android.DocumentTooLargeException
import de.jeanlucmakiola.floret.backup.BackupProblem
import de.jeanlucmakiola.floret.backup.BackupResult
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Export writes [BackupEngine.export] through [BackupCodec] and [BackupFiles];
 * import reads the same path backwards. Neither [BackupFiles] (plain text
 * I/O) nor [BackupEngine] (plain [de.jeanlucmakiola.clockula.domain.backup.BackupContent])
 * know about the other — the codec in between is the only place that knows
 * the JSON shape, same split `data/backup` keeps internally.
 */
@HiltViewModel
class BackupViewModel @Inject internal constructor(
    private val engine: BackupEngine,
    private val files: BackupFiles,
) : ViewModel() {

    private val _busy = MutableStateFlow(false)
    internal val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _events = Channel<BackupEvent>(Channel.CONFLATED)
    internal val events: Flow<BackupEvent> = _events.receiveAsFlow()

    /** `null` means the folder picker was cancelled — a silent no-op. */
    fun onExportFolderPicked(treeUri: String?) {
        if (treeUri == null || _busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                val json = BackupCodec.encode(engine.export())
                val event = files.write(treeUri, json).fold(
                    onSuccess = { BackupEvent.ExportSucceeded },
                    onFailure = {
                        if (it is CancellationException) throw it
                        BackupEvent.ExportFailed
                    },
                )
                _events.trySend(event)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                _events.trySend(BackupEvent.ExportFailed)
            } finally {
                _busy.value = false
            }
        }
    }

    /** `null` means the file picker was cancelled — a silent no-op. Call only after the user has confirmed the replace. */
    fun onImportFilePicked(documentUri: String?) {
        if (documentUri == null || _busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                val result = files.read(documentUri)
                val event = if (result.isSuccess) {
                    applyImport(result.getOrThrow())
                } else {
                    val failure = result.exceptionOrNull()
                    if (failure is CancellationException) throw failure
                    val problem = if (failure is DocumentTooLargeException) BackupProblem.TOO_LARGE else BackupProblem.UNREADABLE
                    BackupEvent.ImportFailed(problem)
                }
                _events.trySend(event)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                _events.trySend(BackupEvent.ImportFailed(BackupProblem.NOT_APPLIED))
            } finally {
                _busy.value = false
            }
        }
    }

    private suspend fun applyImport(text: String): BackupEvent = when (val decoded = BackupCodec.decode(text)) {
        is BackupResult.Success -> {
            engine.import(decoded.value)
            BackupEvent.ImportSucceeded
        }
        is BackupResult.Failure -> BackupEvent.ImportFailed(decoded.problem)
    }
}
