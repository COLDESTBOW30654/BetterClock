package de.jeanlucmakiola.clockula.domain.text

import java.text.Normalizer
import java.util.Locale

/**
 * One copy of "fold a string for comparison", shared by the zone search and the
 * `ALARM_SEARCH_MODE_LABEL` match — two surfaces that must never disagree about
 * whether "cafe" finds "Café" (M9 D18).
 */
object TextFolding {

    /** The combining marks NFD leaves behind once the base letter is separated out. */
    private val COMBINING_MARKS = Regex("\\p{Mn}+")

    /** NFD, combining marks stripped, lowercased through `Locale.ROOT`. */
    fun fold(text: String): String =
        COMBINING_MARKS
            .replace(Normalizer.normalize(text, Normalizer.Form.NFD), "")
            // `Locale.ROOT`, because a Turkish default locale turns "I" into a
            // dotless "ı" and the search silently stops matching for one set of
            // users.
            .lowercase(Locale.ROOT)
            .trim()

    /** Folded substring match. A blank [needle] is **false**, never "matches everything". */
    fun containsFolded(haystack: String, needle: String): Boolean {
        val wanted = fold(needle)
        // A needle that matched everything would dismiss every alarm in the app.
        if (wanted.isEmpty()) return false
        return fold(haystack).contains(wanted)
    }
}
