package de.jeanlucmakiola.clockula.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.jeanlucmakiola.clockula.data.prefs.TimerVibrateMigration
import de.jeanlucmakiola.floret.di.IoDispatcher
import de.jeanlucmakiola.floret.prefs.PrefStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import java.io.File
import javax.inject.Singleton

/**
 * The DataStore half of Clockula's storage. The Room database and its DAOs live
 * next door in `DatabaseModule`.
 */
@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    /** App-local: the store's name stays out of floret-kit, by its roadmap's rule. */
    private const val PREFS_NAME = "clockula_prefs"

    /**
     * Built explicitly rather than through the `preferencesDataStore` delegate so
     * the store's own coroutine scope runs on the kit's IO dispatcher.
     * `@Singleton` gives the same one-instance-per-file guarantee the delegate
     * exists to provide.
     */
    @Provides
    @Singleton
    fun provideDataStore(
        @ApplicationContext context: Context,
        @IoDispatcher io: CoroutineDispatcher,
    ): DataStore<Preferences> = createDataStore(
        scope = CoroutineScope(io + SupervisorJob()),
        produceFile = { context.preferencesDataStoreFile(PREFS_NAME) },
        isFreshInstall = { isFreshInstall(context) },
    )

    /**
     * Never updated since it was installed. Unknown reads as not fresh, which
     * is the migrations' safe side: it keeps what an install already did.
     */
    private fun isFreshInstall(context: Context): Boolean = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.firstInstallTime == info.lastUpdateTime
    }.getOrDefault(false)

    @Provides
    @Singleton
    fun providePrefStore(dataStore: DataStore<Preferences>): PrefStore = PrefStore(dataStore)
}

/**
 * The store's construction, free of [Context] so it can be exercised from a
 * plain JVM unit test.
 *
 * A half-written `clockula_prefs.preferences_pb` — a kill during a write, a
 * bad restore — otherwise throws `CorruptionException` out of
 * `dataStore.data` on every single launch, and nothing between here and the
 * theme catches it. Replacing an unreadable file with empty preferences
 * costs the user their two appearance choices and keeps the app startable;
 * the alternative is an app that can only be fixed by clearing its data.
 *
 * Migrations run before the first read, so nothing ever sees a key they fill.
 * [isFreshInstall] is asked only by them, and only once.
 */
internal fun createDataStore(
    scope: CoroutineScope,
    produceFile: () -> File,
    isFreshInstall: () -> Boolean,
): DataStore<Preferences> = PreferenceDataStoreFactory.create(
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    migrations = listOf(TimerVibrateMigration(isFreshInstall)),
    scope = scope,
    produceFile = produceFile,
)
