package de.jeanlucmakiola.clockula.testing

import de.jeanlucmakiola.clockula.data.appicon.LauncherEntry
import de.jeanlucmakiola.clockula.data.appicon.LauncherEntryManager

/** The launcher entry as a plain field, starting at the manifest default. */
class FakeLauncherEntryManager(var entry: LauncherEntry = LauncherEntry.DEFAULT) : LauncherEntryManager {
    override fun current(): LauncherEntry = entry

    override fun set(entry: LauncherEntry) {
        this.entry = entry
    }

    override fun update(change: (LauncherEntry) -> LauncherEntry): LauncherEntry {
        entry = change(entry)
        return entry
    }
}
