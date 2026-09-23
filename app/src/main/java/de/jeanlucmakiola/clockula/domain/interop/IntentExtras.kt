package de.jeanlucmakiola.clockula.domain.interop

/**
 * A Bundle's contents as plain data. Every accessor is **total**: a key that is
 * absent, holds null, or holds the wrong type all read back as null (M9 D4).
 */
@JvmInline
value class IntentExtras(val values: Map<String, Any?>) {

    fun has(key: String): Boolean = values.containsKey(key)

    /** An `Int` and nothing else — not a Long, not a numeric String. */
    fun int(key: String): Int? = values[key] as? Int

    /** Any `CharSequence`, as its `toString()`. */
    fun string(key: String): String? = (values[key] as? CharSequence)?.toString()

    fun boolean(key: String): Boolean? = values[key] as? Boolean

    /**
     * Null when absent, or when the value is neither a `List<*>` nor an
     * `IntArray`; otherwise the `Int` entries, in order.
     *
     * An `IntArray` counts because `putExtra(EXTRA_DAYS, intArrayOf(2, 3, 4))`
     * is what a caller writes when it does not reach for
     * `putIntegerArrayListExtra`. Reading that back as *absent* rather than as
     * a list would turn a repeating alarm into an enabled one-shot without
     * telling anyone — the exact harm the "non-empty but nothing survived"
     * branch exists to prevent (D8).
     */
    fun intList(key: String): List<Int>? =
        // A list of nothing but rubbish reads back **empty**, not absent: the
        // caller did send a list, and the difference decides whether a repeat
        // the user asked for silently became a one-shot (D8).
        when (val value = values[key]) {
            is List<*> -> value.filterIsInstance<Int>()
            is IntArray -> value.toList()
            else -> null
        }

    /**
     * How many entries the caller actually **sent** under [key], before any
     * type filtering — null when absent or when the value is neither a
     * `List<*>` nor an `IntArray`.
     *
     * [intList] deliberately cannot answer this: it filters, so a list of
     * nothing but rubbish and an explicitly empty list both read back empty.
     * The difference is load-bearing exactly once — `EXTRA_DAYS` (D8) — where
     * "the caller asked for a one-shot" and "the caller asked for a repeat we
     * could not read" must not share an answer, because the second silently
     * becomes an enabled one-shot and a missed alarm next week.
     */
    fun listSize(key: String): Int? = when (val value = values[key]) {
        is List<*> -> value.size
        is IntArray -> value.size
        else -> null
    }

    companion object {
        val EMPTY: IntentExtras = IntentExtras(emptyMap())
    }
}
