package de.jeanlucmakiola.clockula.data.storage

import android.content.Context
import android.os.UserManager
import android.util.Log
import de.jeanlucmakiola.clockula.data.db.ClockulaDatabase
import java.io.File

/** Clockula's three stores, each moved into device-protected storage on its own. */
enum class Store { DATABASE, DATASTORE, UPCOMING_RECORD }

/**
 * Where Clockula keeps its storage: **device-protected**, not the default
 * credential-encrypted storage, so an alarm can ring after a reboot before the
 * phone has been unlocked once (Direct Boot, #37). The database, the DataStore
 * and the one SharedPreferences file all live here; nothing in them is a
 * secret — alarm times, labels, settings — and every clock that rings before
 * first unlock makes the same trade.
 *
 * A credential-encrypted copy of a store is only ever the live one: an install
 * from before #37, a restore of a backup made before it, or a move that failed
 * last time. So on every start while unlocked, [prepare] moves any such copy
 * across, replacing the device-protected one, before anything has opened
 * either. A store whose move fails stays where it is for this process, with
 * nothing lost, and is tried again next start.
 *
 * Which context each store opens through is decided once per process, on the
 * first [prepare] that succeeds, and never changes after: a store already open
 * is never moved under itself. Before the first unlock the credential copies
 * cannot be seen; storage is then ready only if every store has been moved
 * before, and otherwise waits for the unlock, as the alarms always did.
 */
object DeviceStorage {

    /** `files/datastore/…`, where `preferencesDataStoreFile` puts the app's one DataStore. */
    const val DATASTORE_FILE = "datastore/clockula_prefs.preferences_pb"

    /** The upcoming-alarm notices' swipe record (`UpcomingNotifications`). */
    const val UPCOMING_RECORD = "alarm_upcoming_notices"

    /**
     * In device-protected `no_backup`: every store has been moved at least
     * once, so a start before the first unlock may use them. Not backed up,
     * so a restore onto a new device decides afresh.
     */
    private const val MARKER = "storage_device_protected"

    private const val TAG = "DeviceStorage"

    /** Per store, true when it opens device-protected; null until decided. */
    @Volatile
    private var decided: Map<Store, Boolean>? = null

    /** The device-protected context. */
    fun protectedContext(context: Context): Context =
        if (context.isDeviceProtectedStorage) context else context.createDeviceProtectedStorageContext()

    /**
     * The context [store] opens through: device-protected, unless its move
     * failed this process and it stays in its credential-encrypted home.
     */
    fun storeContext(context: Context, store: Store): Context =
        if (decided?.get(store) == false) context.applicationContext ?: context else protectedContext(context)

    /** The DataStore file, where [Store.DATASTORE] lives this process. */
    fun dataStoreFile(context: Context): File = File(storeContext(context, Store.DATASTORE).filesDir, DATASTORE_FILE)

    /**
     * The database's absolute path, where [Store.DATABASE] lives this process.
     * Absolute, so the location does not depend on which context Room
     * resolves it against.
     */
    fun databasePath(context: Context): String =
        storeContext(context, Store.DATABASE).getDatabasePath(ClockulaDatabase.NAME).absolutePath

    /** False between a reboot and the first unlock, on a device with a secure lock screen. */
    fun isUserUnlocked(context: Context): Boolean =
        context.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true

    /**
     * Whether storage can be used now, moving credential-encrypted copies
     * across first when unlocked. Cheap after the first true; safe from any
     * thread and any entry point.
     */
    fun prepare(context: Context): Boolean {
        if (decided != null) return true
        synchronized(this) {
            if (decided != null) return true
            // Null during Application.attachBaseContext; the Application itself then.
            val app = context.applicationContext ?: context
            val protected = protectedContext(app)
            val database = app.getDatabasePath(ClockulaDatabase.NAME)
            val prefs = File(app.dataDir, "shared_prefs/$UPCOMING_RECORD.xml")
            val dataStore = File(app.filesDir, DATASTORE_FILE)
            decided = StorageMigration(
                marker = File(protected.noBackupFilesDir, MARKER),
                unlocked = { isUserUnlocked(app) },
                stores = mapOf(
                    Store.DATABASE to StoreMove(
                        sourceExists = { database.exists() },
                        move = {
                            // Its -wal and -shm too: a stale log left beside
                            // the copy would be replayed into it.
                            protected.deleteDatabase(ClockulaDatabase.NAME)
                            check(protected.moveDatabaseFrom(app, ClockulaDatabase.NAME)) { "database not moved" }
                        },
                    ),
                    Store.UPCOMING_RECORD to StoreMove(
                        sourceExists = { prefs.exists() },
                        move = {
                            protected.deleteSharedPreferences(UPCOMING_RECORD)
                            check(protected.moveSharedPreferencesFrom(app, UPCOMING_RECORD)) { "preferences not moved" }
                        },
                    ),
                    Store.DATASTORE to StoreMove(
                        sourceExists = { dataStore.exists() },
                        move = { moveFile(dataStore, File(protected.filesDir, DATASTORE_FILE)) },
                    ),
                ),
                onMoveFailed = { store, error -> Log.w(TAG, "$store not moved; it stays where it was", error) },
            ).prepare()
            return decided != null
        }
    }
}

/** How one store's credential-encrypted copy is found and moved. */
internal class StoreMove(val sourceExists: () -> Boolean, val move: () -> Unit)

/**
 * The decision behind [DeviceStorage.prepare], free of `Context` so it is
 * JVM-testable: per store, true to open it device-protected, false to leave it
 * credential-encrypted for this process; null when storage must wait for the
 * unlock.
 */
internal class StorageMigration(
    private val marker: File,
    private val unlocked: () -> Boolean,
    private val stores: Map<Store, StoreMove>,
    private val onMoveFailed: (Store, Exception) -> Unit = { _, _ -> },
) {
    fun prepare(): Map<Store, Boolean>? {
        if (!unlocked()) return if (marker.exists()) stores.mapValues { true } else null
        val decided = stores.mapValues { (store, move) ->
            if (!move.sourceExists()) return@mapValues true
            try {
                move.move()
            } catch (error: Exception) {
                onMoveFailed(store, error)
            }
            // Still there: the copy did not complete or the original could not
            // be removed. Either way it is the one with the user's data.
            !move.sourceExists()
        }
        if (decided.values.all { it }) {
            marker.parentFile?.mkdirs()
            marker.createNewFile()
        } else {
            // A locked start must not use a device-protected copy that is
            // behind the credential one this process keeps using.
            marker.delete()
        }
        return decided
    }
}

/**
 * Moves [source] to [target] by copy-then-delete, replacing [target]:
 * credential- and device-protected storage carry different encryption
 * policies, so a rename between them fails. No source, nothing to do.
 */
internal fun moveFile(source: File, target: File) {
    if (!source.exists()) return
    target.parentFile?.mkdirs()
    source.copyTo(target, overwrite = true)
    check(source.delete()) { "copied but could not delete $source" }
}
