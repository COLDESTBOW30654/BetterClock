package de.jeanlucmakiola.clockula.backup

import de.jeanlucmakiola.clockula.data.backup.BACKUP_MAX_BYTES

/** The fixed filename a backup is written to inside the user-chosen folder (`docs/PLAN.md` §7). */
const val BACKUP_FILE_NAME: String = "betterclock-backup-v1.json"

/** A backup to read or write is over [BACKUP_MAX_BYTES]. */
class BackupTooLargeException(cause: Throwable? = null) :
    java.io.IOException("backup exceeds $BACKUP_MAX_BYTES bytes", cause)

/**
 * The on-device side of export/import: writing/reading the JSON text through
 * SAF. [BackupEngine] does not know this is SAF — it only knows these two
 * verbs, so the engine stays JVM-testable with a fake.
 */
interface BackupFiles {
    /** Writes [content] as [BACKUP_FILE_NAME] inside the folder [treeUri] names, overwriting any existing one. */
    suspend fun write(treeUri: String, content: String): Result<Unit>

    /** Reads whatever text is at [documentUri]; fails with [BackupTooLargeException] past the size limit. */
    suspend fun read(documentUri: String): Result<String>
}
