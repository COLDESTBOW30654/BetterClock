package de.jeanlucmakiola.clockula.backup

/** The fixed filename a backup is written to inside the user-chosen folder (`docs/PLAN.md` §7). */
const val BACKUP_FILE_NAME: String = "clockula-backup-v1.json"

/**
 * The on-device side of export/import: writing/reading the JSON text through
 * SAF. [BackupEngine] does not know this is SAF — it only knows these two
 * verbs, so the engine stays JVM-testable with a fake.
 */
interface BackupFiles {
    /** Writes [content] as [BACKUP_FILE_NAME] inside the folder [treeUri] names, overwriting any existing one. */
    suspend fun write(treeUri: String, content: String): Result<Unit>

    /** Reads whatever text is at [documentUri]. */
    suspend fun read(documentUri: String): Result<String>
}
