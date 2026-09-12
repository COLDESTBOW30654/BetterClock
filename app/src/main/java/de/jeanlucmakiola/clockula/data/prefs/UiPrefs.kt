package de.jeanlucmakiola.clockula.data.prefs

import de.jeanlucmakiola.floret.prefs.Pref
import de.jeanlucmakiola.floret.prefs.booleanPref

/** The shell's own on-disk keys — first-launch bookkeeping, not a user setting. */
object UiPrefs {
    /** Whether the POST_NOTIFICATIONS request has been shown once. */
    val notificationPermissionAsked: Pref<Boolean> =
        booleanPref("notification_permission_asked", false)
}
