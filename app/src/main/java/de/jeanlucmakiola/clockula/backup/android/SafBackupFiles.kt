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
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.UUID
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
            val bytes = content.toByteArray(Charsets.UTF_8)
            if (bytes.size > MAX_BACKUP_BYTES) throw IOException("backup exceeds the 8 MiB limit")
            val tree = DocumentFile.fromTreeUri(context, treeUri.toUri())
                ?: error("could not open the chosen folder")
            val temporary = tree.createFile("application/json", "$BACKUP_FILE_NAME.${UUID.randomUUID()}.tmp")
                ?: throw IOException("could not create a temporary backup")
            var keepTemporary = false
            try {
                val stream = context.contentResolver.openOutputStream(temporary.uri)
                    ?: throw IOException("could not open an output stream for ${temporary.uri}")
                stream.use { it.write(bytes) }
                val existing = tree.findFile(BACKUP_FILE_NAME)
                if (existing != null && !existing.delete()) throw IOException("could not remove the previous backup")
                // Some SAF providers cannot rename. Once the old file has been
                // removed, retain the complete temporary file if rename fails.
                keepTemporary = true
                if (!temporary.renameTo(BACKUP_FILE_NAME)) {
                    throw IOException("backup was written as ${temporary.name}; the provider could not rename it")
                }
            } catch (failure: Throwable) {
                if (!keepTemporary) runCatching { temporary.delete() }
                throw failure
            }
        }
    }

    override suspend fun read(documentUri: String): Result<String> = withContext(io) {
        runCatching {
            val stream = context.contentResolver.openInputStream(documentUri.toUri())
                ?: throw IOException("could not open an input stream for $documentUri")
            stream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_BACKUP_BYTES) throw IOException("backup exceeds the 8 MiB limit")
                    output.write(buffer, 0, count)
                }
                output.toString(Charsets.UTF_8.name())
            }
        }
    }

    private companion object {
        const val MAX_BACKUP_BYTES = 8 * 1024 * 1024
    }
}
