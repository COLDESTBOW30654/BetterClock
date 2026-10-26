package de.jeanlucmakiola.clockula.data.prefs

import de.jeanlucmakiola.clockula.domain.screensaver.ScreenSaverStyle
import de.jeanlucmakiola.floret.prefs.Pref
import de.jeanlucmakiola.floret.prefs.booleanPref
import de.jeanlucmakiola.floret.prefs.enumPref

/** The screen saver's on-disk keys, surfaced as `SettingsPrefs.screenSaver`. */
object ScreenSaverPrefs {

    val style: Pref<ScreenSaverStyle> = enumPref("screen_saver_style", ScreenSaverStyle.DIGITAL)

    val nightMode: Pref<Boolean> = booleanPref("screen_saver_night_mode", false)
}
