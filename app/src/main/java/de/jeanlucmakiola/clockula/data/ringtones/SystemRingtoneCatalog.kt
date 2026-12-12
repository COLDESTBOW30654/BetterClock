package de.jeanlucmakiola.clockula.data.ringtones

import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.MediaSources
import de.jeanlucmakiola.clockula.domain.RingtoneOption
import de.jeanlucmakiola.floret.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The device's own alarm sounds, through `RingtoneManager` and the
 * `ContentResolver`. The one documented exception to "a repository takes no
 * dispatcher": a raw provider query dispatches nothing of its own, and every
 * call here is blocking I/O on a cursor.
 *
 * Nothing throws outwards. A stripped ROM, a revoked media grant or an
 * unmounted card yields an empty list, a null title or `false` — the picker
 * discloses that and the alarm's audio still falls through to the device
 * default (M5 D19).
 */
@Singleton
class SystemRingtoneCatalog @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : RingtoneCatalog {

    override suspend fun alarmTones(): List<RingtoneOption> = withContext(io) {
        runCatching {
            val manager = RingtoneManager(context).apply { setType(RingtoneManager.TYPE_ALARM) }
            // `.use`: the cursor owns a `CursorWindow` of hundreds of rows on a
            // stock ROM, and the picker can be opened again and again. Leaving
            // it to the finalizer leaks one window per opening and trips
            // StrictMode's leaked-closable detectors.
            manager.cursor.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        val position = cursor.position
                        val uri = manager.getRingtoneUri(position)?.toString() ?: continue
                        val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX) ?: continue
                        add(RingtoneOption(uri, title))
                    }
                }
            }
        }.getOrDefault(emptyList()).sortedBy { it.title.lowercase() }
            // The app's own sounds first: they are always there, and the device
            // has no way to list them.
            .let { device -> BundledTones.options(context) + device }
    }

    override suspend fun titleOf(uri: String): String? = withContext(io) {
        BundledTones.titleOf(context, uri)?.let { return@withContext it }
        // A sound another app plays carries its own title: naming it would
        // otherwise mean connecting to that app on every editor render.
        MediaSources.decode(uri)?.let { ref ->
            if (ref.mediaId == null) return@withContext context.getString(R.string.media_resume_title, ref.app.label)
            return@withContext listOf(ref.title, ref.app.label).filter { it.isNotBlank() }
                .joinToString(" · ")
                .ifEmpty { null }
        }
        val parsed = runCatching { Uri.parse(uri) }.getOrNull() ?: return@withContext null
        // The ringtone's own title first; a SAF document has none, so its
        // display name answers instead.
        runCatching { RingtoneManager.getRingtone(context, parsed)?.getTitle(context) }.getOrNull()
            ?: displayName(parsed)
    }

    override suspend fun isPlayable(uri: String): Boolean = withContext(io) {
        // Installed and still sharing its library is as much as can be known
        // without asking the app to play; the ring falls back on the rest.
        MediaSources.decode(uri)?.let { ref ->
            return@withContext runCatching {
                context.packageManager.getServiceInfo(
                    ComponentName(ref.app.packageName, ref.app.serviceClass),
                    0,
                )
                true
            }.getOrDefault(false)
        }
        val parsed = BundledTones.playable(context, uri) ?: return@withContext false
        runCatching {
            context.contentResolver.openInputStream(parsed)?.use { true } ?: false
        }.getOrDefault(false)
    }

    override suspend fun persistPickedDocument(uri: String): Boolean = withContext(io) {
        val parsed = runCatching { Uri.parse(uri) }.getOrNull() ?: return@withContext false
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                parsed,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
            true
        }.getOrDefault(false)
    }

    private fun displayName(uri: Uri): String? {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return uri.lastPathSegment
        return runCatching {
            context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull()
    }
}
