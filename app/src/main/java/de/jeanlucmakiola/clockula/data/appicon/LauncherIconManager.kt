package de.jeanlucmakiola.clockula.data.appicon

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** The launcher icon the app shows for itself. */
enum class LauncherIcon { BLOOM, PLAIN }

/** One component-enable change in an [iconWritePlan]. */
data class IconAliasChange(val icon: LauncherIcon, val enabled: Boolean)

/**
 * Interpret the `PlainIconAlias` component-enabled state as a [LauncherIcon].
 * Only [PackageManager.COMPONENT_ENABLED_STATE_ENABLED] means the plain icon is
 * active; `DEFAULT` (never switched) and `DISABLED` both resolve to the
 * manifest default, the bloom.
 */
fun launcherIconFor(plainAliasState: Int): LauncherIcon =
    if (plainAliasState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
        LauncherIcon.PLAIN
    } else {
        LauncherIcon.BLOOM
    }

/**
 * The ordered enable/disable steps to switch the launcher icon to [target].
 * Always **enables the target alias first, then disables the other**: the two
 * `setComponentEnabledSetting` calls are not atomic, and this order means the
 * only transient a launcher can observe is a harmless two-entry state, never a
 * zero-entry one that would briefly drop the app from the launcher.
 */
fun iconWritePlan(target: LauncherIcon): List<IconAliasChange> =
    listOf(IconAliasChange(target, enabled = true)) +
        LauncherIcon.entries.filter { it != target }.map { IconAliasChange(it, enabled = false) }

/**
 * Switches the launcher icon between the bloom mark and a plain clock, as
 * Calendula does for its launcher name. The seam keeps the settings
 * ViewModel JVM-testable; [SystemLauncherIconManager] is the real one.
 */
interface LauncherIconManager {
    /** The launcher icon currently in effect. Blocking: a binder round-trip. */
    fun current(): LauncherIcon

    /** Switch the launcher icon to [icon] (cheap if already active). Blocking. */
    fun set(icon: LauncherIcon)
}

/**
 * Enables/disables the two `<activity-alias>` launcher entries. The
 * component-enabled state is the single source of truth — there is no
 * persisted preference — so [current] reads it straight from [PackageManager]
 * and the two always agree.
 *
 * The decision logic lives in the pure [launcherIconFor] / [iconWritePlan]
 * above (JVM-tested); this class is only the thin framework seam.
 */
@Singleton
class SystemLauncherIconManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : LauncherIconManager {
    private val packageManager: PackageManager get() = context.packageManager

    // The package is the applicationId (carrying the .debug / .releasetest
    // suffix), the class the namespace: the manifest's ".PlainIconAlias"
    // resolves against the namespace. ComponentName(context, ".PlainIconAlias")
    // would prepend the applicationId to the class too and fail on every
    // suffixed build.
    private fun component(icon: LauncherIcon): ComponentName {
        val simpleName = when (icon) {
            LauncherIcon.BLOOM -> "BloomIconAlias"
            LauncherIcon.PLAIN -> "PlainIconAlias"
        }
        return ComponentName(context.packageName, "$NAMESPACE.$simpleName")
    }

    override fun current(): LauncherIcon =
        launcherIconFor(packageManager.getComponentEnabledSetting(component(LauncherIcon.PLAIN)))

    override fun set(icon: LauncherIcon) {
        for (change in iconWritePlan(icon)) {
            val state = if (change.enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            packageManager.setComponentEnabledSetting(component(change.icon), state, PackageManager.DONT_KILL_APP)
        }
    }

    private companion object {
        /** The app's namespace, not its applicationId. Kept in sync with `app/build.gradle.kts`. */
        const val NAMESPACE = "de.jeanlucmakiola.clockula"
    }
}
