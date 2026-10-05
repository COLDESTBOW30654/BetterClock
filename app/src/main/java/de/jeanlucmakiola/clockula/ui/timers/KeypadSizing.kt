package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.min

/**
 * The key size and gap a [TimerKeypad] uses inside a [maxWidth] × [maxHeight]
 * box. [fits] is false only when even [TimersDefaults.KeypadKeySizeMin] keys
 * overflow the box.
 */
internal data class KeypadSizing(val keySize: Dp, val keyGap: Dp, val fits: Boolean)

/**
 * The largest keypad that fits the box, between [minKey] and [maxKey]. The gap
 * stays the same fraction of a key, so a shrunk grid keeps the large one's
 * proportions rather than closing up. A box with room to spare gets [maxKey]:
 * on a normal phone the keypad looks as it always did.
 */
internal fun keypadSizing(
    maxWidth: Dp,
    maxHeight: Dp,
    minKey: Dp = TimersDefaults.KeypadKeySizeMin,
    maxKey: Dp = TimersDefaults.KeypadKeySizeLarge,
): KeypadSizing {
    val gapRatio = TimersDefaults.KeypadKeyGapLarge / TimersDefaults.KeypadKeySizeLarge
    // n keys and n - 1 gaps along each axis, all in units of one key.
    val byWidth = maxWidth / (KEYPAD_COLUMNS + (KEYPAD_COLUMNS - 1) * gapRatio)
    val byHeight = maxHeight / (KEYPAD_ROWS + (KEYPAD_ROWS - 1) * gapRatio)
    val ideal = min(byWidth, byHeight)
    val key = ideal.coerceIn(minKey, maxKey)
    // Scaled from the large gap rather than `key * gapRatio`, so the full-size
    // keypad gets exactly its 14 dp rather than a float's 13.999999.
    val gap = TimersDefaults.KeypadKeyGapLarge * (key / TimersDefaults.KeypadKeySizeLarge)
    return KeypadSizing(keySize = key, keyGap = gap, fits = ideal >= minKey)
}

private const val KEYPAD_COLUMNS = 3
private const val KEYPAD_ROWS = 4
