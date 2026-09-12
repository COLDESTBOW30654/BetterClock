package de.jeanlucmakiola.clockula.domain

/** One selectable device sound: its content URI and the title to show. */
data class RingtoneOption(val uri: String, val title: String)

object Ringtones {
    /** The reserved "no audio" choice. A private scheme, so no provider URI can collide. */
    const val SILENT_URI: String = "clockula://silent"

    fun isSilent(uri: String?): Boolean = uri == SILENT_URI

    /** Trimmed; blank becomes null. [SILENT_URI] passes through unchanged. */
    fun normalise(uri: String?): String? = uri?.trim()?.takeIf { it.isNotEmpty() }
}
