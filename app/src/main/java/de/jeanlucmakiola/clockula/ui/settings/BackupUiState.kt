package de.jeanlucmakiola.clockula.ui.settings

import de.jeanlucmakiola.clockula.data.backup.BackupProblem

/**
 * A one-off result the screen shows as a snackbar and then forgets. A failure
 * carries a category the screen can put into words, never an exception's own
 * English message.
 */
internal sealed interface BackupEvent {
    data object ExportSucceeded : BackupEvent
    data object ExportFailed : BackupEvent
    data object ImportSucceeded : BackupEvent
    data class ImportFailed(val problem: BackupProblem) : BackupEvent
}
