package de.jeanlucmakiola.clockula.backup.android

import android.content.Context
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.backup.BACKUP_FILE_NAME
import de.jeanlucmakiola.clockula.backup.BackupFiles
import de.jeanlucmakiola.floret.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SAF, through [DocumentFile] — the family's own export-module shape
 * (`docs/PLAN.md` §7), read and write both as blocking I/O on
 * [IoDispatcher], the same posture `SystemRingtoneCatalog` already uses for
 * a raw provider/content call.
 */
@Singleton
class SafBackupFiles @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) : BackupFiles {

    override suspend fun write(treeUri: String, content: String): Result<Unit> = withContext(io) {
        runCatching {
            val tree = DocumentFile.fromTreeUri(context, treeUri.toUri())
                ?: error("could not open the chosen folder")
            tree.findFile(BACKUP_FILE_NAME)?.delete()
            val file = tree.createFile("application/json", BACKUP_FILE_NAME)
                ?: error("could not create $BACKUP_FILE_NAME")
            val stream = context.contentResolver.openOutputStream(file.uri)
                ?: throw IOException("could not open an output stream for ${file.uri}")
            stream.use { it.write(content.toByteArray(Charsets.UTF_8)) }
        }
    }

    override suspend fun read(documentUri: String): Result<String> = withContext(io) {
        runCatching {
            val stream = context.contentResolver.openInputStream(documentUri.toUri())
                ?: throw IOException("could not open an input stream for $documentUri")
            stream.use { it.readBytes().toString(Charsets.UTF_8) }
        }
    }
}
