package de.jeanlucmakiola.clockula.data.prefs

import de.jeanlucmakiola.floret.prefs.Appearance
import de.jeanlucmakiola.floret.prefs.AppearancePrefs
import de.jeanlucmakiola.floret.prefs.PrefStore
import de.jeanlucmakiola.floret.prefs.ThemeMode
import de.jeanlucmakiola.floret.prefs.appearance
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Clockula's app preferences. M1 covers the appearance slice only; M2 adds the
 * clock defaults and the stopwatch running state to this same class.
 */
@Singleton
class SettingsPrefs @Inject constructor(private val store: PrefStore) {

    // Built once, not per access: a collector keyed on the flow instance (as
    // `collectAsStateWithLifecycle` is) would otherwise tear down and restart
    // the DataStore collection on every recomposition.
    val appearance: Flow<Appearance> = store.appearance()

    val themeMode: Flow<ThemeMode> = store.flow(AppearancePrefs.themeMode)

    val dynamicColor: Flow<Boolean> = store.flow(AppearancePrefs.dynamicColor)

    suspend fun setThemeMode(mode: ThemeMode) = store.set(AppearancePrefs.themeMode, mode)

    suspend fun setDynamicColor(enabled: Boolean) = store.set(AppearancePrefs.dynamicColor, enabled)
}
