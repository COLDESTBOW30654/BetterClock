package de.jeanlucmakiola.clockula.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter
import de.jeanlucmakiola.clockula.ui.common.AdaptiveOptionPicker

/** [SilenceAfter.NEVER] is "Never" in words, never "0 minutes". */
@Composable
internal fun silenceAfterText(minutes: Int): String = if (minutes == SilenceAfter.NEVER) {
    stringResource(R.string.silence_after_never)
} else {
    pluralStringResource(R.plurals.silence_after_minutes, minutes, minutes)
}

/**
 * "Silence after" is app-wide only (#17): no alarm or timer overrides it, so
 * this picker has no "App default" rung. A stored value no choice matches (a
 * backup can carry any minute up to the hard stop) is offered too, in its
 * place, so the picker always shows what is selected and can put it back.
 */
@Composable
internal fun SilenceAfterPicker(
    selected: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val finite = (SilenceAfter.CHOICES + selected).filter { it != SilenceAfter.NEVER }.distinct().sorted()
    AdaptiveOptionPicker(
        title = stringResource(R.string.settings_silence_after),
        options = finite + SilenceAfter.NEVER,
        selected = selected,
        label = { silenceAfterText(it) },
        onSelect = onSelect,
        onDismiss = onDismiss,
    )
}
