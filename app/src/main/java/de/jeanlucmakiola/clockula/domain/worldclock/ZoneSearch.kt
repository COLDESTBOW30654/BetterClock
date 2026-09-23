package de.jeanlucmakiola.clockula.domain.worldclock

import de.jeanlucmakiola.clockula.domain.text.TextFolding

object ZoneSearch {

    /** Every run of characters that is neither a letter nor a digit — one word break. */
    private val WORD_BREAK = Regex("[^\\p{L}\\p{N}]+")

    /**
     * NFD, combining marks stripped, lowercased through `Locale.ROOT`, trimmed.
     * Delegated to [TextFolding] since M9: the label search folds the same way,
     * and a second copy is how two surfaces start disagreeing (M9 D18).
     */
    fun fold(text: String): String = TextFolding.fold(text)

    /** [fold] split on every run of non-letter, non-digit characters; blanks dropped. */
    fun words(text: String): List<String> =
        fold(text).split(WORD_BREAK).filter(String::isNotEmpty)

    /**
     * True when **every** word of [query] is a prefix of **some** word of
     * [entry]'s city, country or zone id. A blank query matches everything.
     *
     * A prefix on a word rather than a substring sweep: "york" and "new yor"
     * both find New York, in either order, while "erl" does not find Berlin —
     * which is what keeps a three-letter query from turning into forty hits.
     */
    fun matches(entry: ZoneEntry, query: String): Boolean {
        val wanted = words(query)
        if (wanted.isEmpty()) return true
        val haystack = words(entry.city) + words(entry.country.orEmpty()) + words(entry.zoneId)
        return wanted.all { word -> haystack.any { it.startsWith(word) } }
    }

    /** [entries] filtered by [matches], input order preserved. */
    fun filter(entries: List<ZoneEntry>, query: String): List<ZoneEntry> =
        entries.filter { matches(it, query) }
}
