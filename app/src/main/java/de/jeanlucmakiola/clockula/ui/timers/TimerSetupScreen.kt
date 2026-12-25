package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.domain.timer.TimerDurationEntry
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIcon
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSubScaffold
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Adding a timer, full screen — Google Clock's own calculator keypad rather
 * than a sheet or an inline card: the one thing this page does is take a
 * duration, and it gets the whole screen to do it in. No presets here; the
 * keypad and the "00" key already make a round number fast to type (D23's
 * rationale for the old inline/sheet split no longer applies once there is no
 * list to stay behind).
 *
 * [onBack] both cancels and — after a successful Start — returns to the list,
 * since "Start" is still the commit point: the row exists and is running the
 * moment it is created (D23).
 */
@Composable
fun TimerSetupScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TimersViewModel = hiltViewModel(),
) {
    // Saveable, not remembered: the typed digits survive rotation *and*
    // process death, same as the state they replaced (D23).
    var digits by rememberSaveable { mutableStateOf("") }
    val entry = TimerDurationEntry(digits)

    fun start() {
        viewModel.onStartNew(entry.duration)
        onBack()
    }

    AdaptiveSubScaffold(
        title = stringResource(R.string.timers_set_title),
        onBack = onBack,
        modifier = modifier,
        predictiveBack = true,
        scrollable = false,
    ) {
        TimerInputPanel(
            entry = entry,
            onEntryChange = { digits = it.digits },
            onStart = ::start,
            // The lower half of the screen is the thumb zone on a one-handed
            // phone grip; centring the keypad would leave the heaviest,
            // most-tapped surface at the hardest reach.
            keypadInThumbZone = true,
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, top = 24.dp, end = 16.dp, bottom = 32.dp),
        )
    }
}

/**
 * The readout, keypad and Start row, laid out so all three always fit on one
 * screen: the keypad takes whatever height the readout and Start row leave and
 * shrinks its keys to fit ([keypadSizing]), down to the 48 dp touch-target
 * minimum. A landscape box puts the keypad beside the other two instead, since
 * stacking them would leave the keypad almost no height at all.
 *
 * [keypadInThumbZone] anchors the keypad to the bottom of its space rather than
 * stacking it right under the readout. Shared with the Timers tab's empty-state
 * inline input, which stacks.
 */
@Composable
internal fun TimerInputPanel(
    entry: TimerDurationEntry,
    onEntryChange: (TimerDurationEntry) -> Unit,
    onStart: () -> Unit,
    keypadInThumbZone: Boolean,
    modifier: Modifier = Modifier,
) {
    val keypad = @Composable { keypadModifier: Modifier, alignment: Alignment ->
        FittedTimerKeypad(
            onDigit = { onEntryChange(entry.plusDigit(it)) },
            onDoubleZero = { onEntryChange(entry.plusDoubleZero()) },
            onBackspace = { onEntryChange(entry.backspace()) },
            alignment = alignment,
            modifier = keypadModifier,
        )
    }
    val startRow = @Composable {
        StartRow(
            entry = entry,
            onClear = { onEntryChange(entry.cleared()) },
            onStart = onStart,
        )
    }

    BoxWithConstraints(modifier = modifier) {
        if (maxWidth > maxHeight) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Readout(entry = entry)
                    Spacer(Modifier.height(PanelGap))
                    startRow()
                }
                Spacer(Modifier.width(PanelGap))
                keypad(Modifier.weight(1f).fillMaxHeight(), Alignment.Center)
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Readout(entry = entry)
                Spacer(Modifier.height(PanelGap))
                // Weighted, so it is measured last and gets exactly the
                // height the readout and Start row leave over.
                keypad(
                    Modifier
                        .weight(1f, fill = keypadInThumbZone)
                        .fillMaxWidth(),
                    if (keypadInThumbZone) Alignment.BottomCenter else Alignment.TopCenter,
                )
                Spacer(Modifier.height(PanelGap))
                startRow()
            }
        }
    }
}

/**
 * A [TimerKeypad] at the largest size its box allows. In the rare box too
 * short for even minimum-size keys (split screen at a large display size),
 * the keypad scrolls within its own slot rather than pushing the readout or
 * Start off screen.
 */
@Composable
private fun FittedTimerKeypad(
    onDigit: (Char) -> Unit,
    onDoubleZero: () -> Unit,
    onBackspace: () -> Unit,
    alignment: Alignment,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier, contentAlignment = alignment) {
        val sizing = keypadSizing(maxWidth = maxWidth, maxHeight = maxHeight)
        TimerKeypad(
            onDigit = onDigit,
            onDoubleZero = onDoubleZero,
            onBackspace = onBackspace,
            keySize = sizing.keySize,
            keyGap = sizing.keyGap,
            modifier = if (sizing.fits) Modifier else Modifier.verticalScroll(rememberScrollState()),
        )
    }
}

/** Shared with the Timers tab's own empty-state inline input. */
@Composable
internal fun Readout(entry: TimerDurationEntry, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TimerDurationReadout(entry = entry)
        if (!entry.isEmpty && !entry.canStart) {
            val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
            AdaptiveText(
                text = stringResource(R.string.timers_setup_range_hint),
                style = if (isMiuix) MiuixTheme.textStyles.footnote1 else MaterialTheme.typography.bodySmall,
                color = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The play button — bigger than a normal icon button and filled rather than
 * tonal, since it is the one unambiguous primary action on the screen and
 * Google Clock marks it the same way — stays dead centre and never moves:
 * Clear sits in a fixed slot beside it and only fades/scales into that slot,
 * rather than sharing a centred row that would shift Start sideways the
 * moment Clear appears.
 *
 * Also shared with the Timers tab's empty-state inline input.
 */
@Composable
internal fun StartRow(
    entry: TimerDurationEntry,
    onClear: () -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val start = stringResource(R.string.timers_setup_start)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(StartButtonSize),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = !entry.isEmpty,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier.offset(x = -(StartButtonSize / 2 + ClearButtonGap + ClearButtonSize / 2)),
        ) {
            if (isMiuix) {
                MiuixIconButton(
                    onClick = onClear,
                    backgroundColor = MiuixTheme.colorScheme.surfaceContainerHigh,
                    minWidth = ClearButtonSize,
                    minHeight = ClearButtonSize,
                    cornerRadius = ClearButtonSize / 2,
                ) {
                    AdaptiveIcon(
                        imageVector = AppIcons.deleteOutline(),
                        contentDescription = stringResource(R.string.timers_setup_clear),
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }
            } else {
                FilledTonalIconButton(
                    onClick = onClear,
                    modifier = Modifier.size(ClearButtonSize),
                ) {
                    Icon(
                        imageVector = AppIcons.deleteOutline(),
                        contentDescription = stringResource(R.string.timers_setup_clear),
                    )
                }
            }
        }
        if (isMiuix) {
            MiuixIconButton(
                onClick = onStart,
                enabled = entry.canStart,
                backgroundColor = if (entry.canStart) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.surfaceContainerHigh
                },
                minWidth = StartButtonSize,
                minHeight = StartButtonSize,
                cornerRadius = StartButtonSize / 2,
                modifier = Modifier.semantics { contentDescription = start },
            ) {
                AdaptiveIcon(
                    imageVector = AppIcons.play(),
                    contentDescription = null,
                    tint = if (entry.canStart) {
                        MiuixTheme.colorScheme.onPrimary
                    } else {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    },
                    modifier = Modifier.size(StartButtonSize * 0.42f),
                )
            }
        } else {
            FilledIconButton(
                onClick = onStart,
                enabled = entry.canStart,
                modifier = Modifier
                    .size(StartButtonSize)
                    .semantics { contentDescription = start },
            ) {
                Icon(
                    imageVector = AppIcons.play(),
                    contentDescription = null,
                    modifier = Modifier.size(StartButtonSize * 0.45f),
                )
            }
        }
    }
}

/** Between the readout, the keypad and the Start row. */
private val PanelGap = 24.dp

/** Comfortably past a normal icon button: the one unambiguous action gets the emphasis. */
private val StartButtonSize = 96.dp
private val ClearButtonSize = StartButtonSize * 0.6f
private val ClearButtonGap = 20.dp
