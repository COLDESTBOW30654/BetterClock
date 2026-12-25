package de.jeanlucmakiola.clockula.data.appicon

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.floret.android.LauncherAliasSwitcher
import javax.inject.Inject
import javax.inject.Singleton

/** The launcher icon the app shows for itself. */
enum class LauncherIcon { PLAIN, BLOOM }

/**
 * What the launcher shows for the app. Each icon is one `<activity-alias>` in
 * the manifest, and exactly one is enabled at a time. [ALL]'s order is the
 * order an interrupted switch, with two enabled, is read in.
 */
data class LauncherEntry(val icon: LauncherIcon) {
    companion object {
        /** The manifest's enabled alias: what a fresh install shows. */
        val DEFAULT = LauncherEntry(LauncherIcon.PLAIN)

        /** Every alias, the manifest default first. */
        val ALL: List<LauncherEntry> = LauncherIcon.entries.map(::LauncherEntry)
    }
}

/**
 * Switches the launcher icon between the plain clock mark and the alternate
 * flower mark. The seam keeps the settings ViewModel JVM-testable;
 * [SystemLauncherEntryManager] is the real one.
 */
interface LauncherEntryManager {
    /** The launcher entry currently in effect. Blocking: binder round-trips. */
    fun current(): LauncherEntry

    /** Switch the launcher entry to [entry] (cheap if already active). Blocking. */
    fun set(entry: LauncherEntry)

    /**
     * Applies [change] to the entry in effect and switches to the result, as
     * one step: two changes never interleave their enable/disable writes, and
     * each starts from what the other left. Returns the entry now in effect.
     * Blocking.
     */
    fun update(change: (LauncherEntry) -> LauncherEntry): LauncherEntry
}

/**
 * The two `<activity-alias>` launcher entries, switched by floret's
 * [LauncherAliasSwitcher]. The component-enabled state is the single source of
 * truth — there is no persisted preference — so [current] reads it straight
 * from `PackageManager` and the two always agree.
 */
@Singleton
class SystemLauncherEntryManager @Inject constructor(
    @param:ApplicationContext context: Context,
) : LauncherEntryManager {
    // The app's namespace, not its applicationId: the manifest's
    // ".PlainIconAlias" resolves against the namespace, while the package
    // carries io.github.coldestbow30654.betterclock (plus .debug / .releasetest).
    private val switcher = LauncherAliasSwitcher(
        context = context,
        namespace = "de.jeanlucmakiola.clockula",
        aliases = LauncherEntry.ALL.associateWith(::aliasName),
        default = LauncherEntry.DEFAULT,
    )

    // One lock for reads and writes: interleaved, two switches could each
    // disable the alias the other just enabled and leave none.
    private val lock = Any()

    override fun current(): LauncherEntry = synchronized(lock) { switcher.current() }

    override fun set(entry: LauncherEntry) = synchronized(lock) { switcher.set(entry) }

    override fun update(change: (LauncherEntry) -> LauncherEntry): LauncherEntry = synchronized(lock) {
        switcher.set(change(switcher.current()))
        switcher.current()
    }
}

internal fun aliasName(entry: LauncherEntry): String = when (entry.icon) {
    LauncherIcon.PLAIN -> "PlainIconAlias"
    LauncherIcon.BLOOM -> "BloomIconAlias"
}
