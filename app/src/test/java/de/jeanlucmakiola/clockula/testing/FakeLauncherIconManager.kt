package de.jeanlucmakiola.clockula.testing

import de.jeanlucmakiola.clockula.data.appicon.LauncherIcon
import de.jeanlucmakiola.clockula.data.appicon.LauncherIconManager

/** The launcher icon as a plain field, starting at the manifest default. */
class FakeLauncherIconManager(var icon: LauncherIcon = LauncherIcon.BLOOM) : LauncherIconManager {
    override fun current(): LauncherIcon = icon

    override fun set(icon: LauncherIcon) {
        this.icon = icon
    }
}
