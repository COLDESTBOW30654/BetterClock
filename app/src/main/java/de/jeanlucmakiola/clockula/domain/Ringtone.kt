package de.jeanlucmakiola.clockula.domain

/** One selectable device sound: its content URI and the title to show. */
data class RingtoneOption(val uri: String, val title: String)

object Ringtones {
    /** The reserved "no audio" choice. A private scheme, so no provider URI can collide. */
    const val SILENT_URI: String = "betterclock://silent"

    fun isSilent(uri: String?): Boolean = uri == SILENT_URI

    /**
     * The "Timer expired" sound Clockula ships in its own resources. Stored under
     * the private scheme rather than as an `android.resource://` URI, which
     * carries the package name and so would break between a debug and a release
     * build, or after a restore into the other one.
     */
    const val TIMER_EXPIRED_URI: String = "betterclock://tone/timer_expired"

    /** True for a sound bundled with the app rather than one the device provides. */
    fun isBundled(uri: String?): Boolean = uri == TIMER_EXPIRED_URI

    /** Trimmed; blank becomes null. [SILENT_URI] passes through unchanged. */
    fun normalise(uri: String?): String? = uri?.trim()?.takeIf { it.isNotEmpty() }
}
