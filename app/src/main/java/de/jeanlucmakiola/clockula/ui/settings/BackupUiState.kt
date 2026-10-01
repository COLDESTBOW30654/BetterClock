package de.jeanlucmakiola.clockula.ui.settings

/** A one-off result the screen shows as a snackbar and then forgets. */
internal sealed interface BackupEvent {
    data object ExportSucceeded : BackupEvent
    data class ExportFailed(val reason: String) : BackupEvent
    data object ImportSucceeded : BackupEvent
    data class ImportFailed(val reason: String) : BackupEvent
}
