package de.jeanlucmakiola.clockula.data.storage

import android.content.Context
import android.os.UserManager
import android.util.Log
import de.jeanlucmakiola.clockula.data.db.ClockulaDatabase
import java.io.File

/**
 * Where Clockula keeps its storage: **device-protected**, not the default
 * credential-encrypted storage, so an alarm can ring after a reboot before the
 * phone has been unlocked once (Direct Boot, #37). The database, the DataStore
 * and the one SharedPreferences file all live here; nothing in them is a
 * secret — alarm times, labels, settings — and every clock that rings before
 * first unlock makes the same trade.
 *
 * Installs from before #37 kept all three in credential-encrypted storage.
 * [prepare] moves them across once, the first time the app runs unlocked,
 * before anything has opened them; until then a process started before first
 * unlock leaves storage alone and the alarms wait for the unlock, as they
 * always did.
 */
object DeviceStorage {

    /** `files/datastore/…`, where `preferencesDataStoreFile` puts the app's one DataStore. */
    const val DATASTORE_FILE = "datastore/clockula_prefs.preferences_pb"

    /** The upcoming-alarm notices' swipe record (`UpcomingNotifications`). */
    const val UPCOMING_RECORD = "alarm_upcoming_notices"

    /** In device-protected `no_backup`: a restore onto a new device migrates again, harmlessly. */
    private const val MARKER = "storage_device_protected"

    @Volatile
    private var ready = false

    /** The device-protected context every store is opened through. */
    fun context(context: Context): Context =
        if (context.isDeviceProtectedStorage) context else context.createDeviceProtectedStorageContext()

    /** The DataStore file, in device-protected storage. */
    fun dataStoreFile(context: Context): File = File(context(context).filesDir, DATASTORE_FILE)

    /**
     * The database's absolute path, in device-protected storage. Absolute, so
     * the location does not depend on which context Room resolves it against.
     */
    fun databasePath(context: Context): String = context(context).getDatabasePath(ClockulaDatabase.NAME).absolutePath

    /** False between a reboot and the first unlock, on a device with a secure lock screen. */
    fun isUserUnlocked(context: Context): Boolean =
        context.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true

    /**
     * Whether storage can be used now, moving it into device-protected storage
     * first if this install has not yet. Cheap after the first true; safe to
     * call from any thread and any entry point.
     */
    fun prepare(context: Context): Boolean {
        if (ready) return true
        synchronized(this) {
            if (ready) return true
            val app = context.applicationContext ?: context
            val protected = context(app)
            ready = StorageMigration(
                marker = File(protected.noBackupFilesDir, MARKER),
                unlocked = { isUserUnlocked(app) },
                moves = listOf(
                    { check(protected.moveDatabaseFrom(app, ClockulaDatabase.NAME)) { "database not moved" } },
                    {
                        check(protected.moveSharedPreferencesFrom(app, UPCOMING_RECORD)) { "preferences not moved" }
                    },
                    { moveFile(File(app.filesDir, DATASTORE_FILE), File(protected.filesDir, DATASTORE_FILE)) },
                ),
                onMoveFailed = { error -> Log.w(TAG, "Storage move failed; the old copy is left in place", error) },
            ).prepare()
            return ready
        }
    }

    private const val TAG = "DeviceStorage"
}

/**
 * The one-time move into device-protected storage, free of `Context` so the
 * decision is JVM-testable.
 *
 * A failed move is logged and the marker written all the same: the store then
 * starts empty in its new home, and the old copy is left where it was rather
 * than deleted. Retrying on every launch instead would, the day it finally
 * worked, copy the old data over everything set since.
 */
internal class StorageMigration(
    private val marker: File,
    private val unlocked: () -> Boolean,
    private val moves: List<() -> Unit>,
    private val onMoveFailed: (Exception) -> Unit = {},
) {
    /** True once storage is in device-protected storage; false while that has to wait for the unlock. */
    fun prepare(): Boolean {
        if (marker.exists()) return true
        if (!unlocked()) return false
        for (move in moves) {
            try {
                move()
            } catch (error: Exception) {
                onMoveFailed(error)
            }
        }
        marker.parentFile?.mkdirs()
        marker.createNewFile()
        return true
    }
}

/**
 * Moves [source] to [target] by copy-then-delete: credential- and
 * device-protected storage carry different encryption policies, so a rename
 * between them fails. No source, nothing to do.
 */
internal fun moveFile(source: File, target: File) {
    if (!source.exists()) return
    target.parentFile?.mkdirs()
    source.copyTo(target, overwrite = true)
    check(source.delete()) { "copied but could not delete $source" }
}
