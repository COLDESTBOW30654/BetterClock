package de.jeanlucmakiola.clockula.ui.stopwatch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.format.StopwatchFormat
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.MiuixHorizontalInset
import de.jeanlucmakiola.clockula.ui.common.pressMotion
import de.jeanlucmakiola.clockula.ui.theme.ClockulaReadoutDefaults
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.miuixDisplayReadoutStyle
import de.jeanlucmakiola.clockula.ui.theme.miuixStopwatchReadoutStyle
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedSurface
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.identity.animateContentSizeMotion
import de.jeanlucmakiola.floret.identity.rememberReduceMotion
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.time.Duration

/**
 * The hero readout and the controls, fixed above the lap list: scrolling a long
 * list must never put Lap out of reach mid-run (D10).
 *
 * The readout is **two strings** — the seconds at the hero scale and the
 * hundredths two ranks down, baseline-aligned (D5). A readout whose hundredths
 * are the same size as its seconds makes the fastest-changing glyphs the
 * loudest ones; splitting it is `PLAN.md` §8's "refinement comes from shape,
 * colour, space and motion, never from enlarging text" applied to the one
 * surface §8 says the design lives on.
 */
@Composable
internal fun StopwatchReadoutPanel(
    mode: StopwatchState,
    elapsed: Duration,
    hasLaps: Boolean,
    canLap: Boolean,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val readout = StopwatchFormat.readout(elapsed)
    val description = stringResource(R.string.stopwatch_readout, readout.text)

    if (isMiuix) {
        MiuixCard(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = MiuixHorizontalInset),
            cornerRadius = MiuixCardDefaults.CornerRadius,
            colors = MiuixCardDefaults.defaultColors(
                color = if (mode == StopwatchState.RUNNING) {
                    MiuixTheme.colorScheme.surfaceContainer
                } else {
                    MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f)
                },
            ),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val dialSize = minOf(maxWidth, if (hasLaps) 232.dp else 272.dp)
                    val compactReadout = dialSize < 260.dp || readout.major.length > 5
                    Box(Modifier.size(dialSize), contentAlignment = Alignment.Center) {
                        MiuixMinuteRing(elapsed = elapsed, mode = mode)
                        Row(
                            modifier = Modifier
                                .animateContentSizeMotion()
                                .semantics(mergeDescendants = true) { contentDescription = description },
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            MiuixText(
                                text = readout.major,
                                style = if (compactReadout) {
                                    miuixDisplayReadoutStyle()
                                } else {
                                    miuixStopwatchReadoutStyle()
                                },
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            MiuixText(
                                text = readout.hundredths,
                                style = MiuixTheme.textStyles.headline2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(bottom = 6.dp),
                                maxLines = 1,
                            )
                        }
                    }
                }
                MiuixStopwatchControls(
                    mode = mode,
                    canLap = canLap,
                    onStart = onStart,
                    onPause = onPause,
                    onLap = onLap,
                    onReset = onReset,
                )
            }
        }
        return
    }

    GroupedSurface(
        position = Position.Alone,
        modifier = modifier.padding(horizontal = GroupedListInset),
        color = containerFor(mode),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val dialSize = minOf(maxWidth, if (hasLaps) 232.dp else 272.dp)
                val compactReadout = dialSize < 260.dp || readout.major.length > 5
                Box(Modifier.size(dialSize), contentAlignment = Alignment.Center) {
                    MinuteRing(elapsed = elapsed, mode = mode)
                    Row(
                        // So 9:59 becoming 10:00 eases rather than jumps — the pill's
                        // own treatment.
                        modifier = Modifier
                            .animateContentSizeMotion()
                            .semantics(mergeDescendants = true) { contentDescription = description },
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = readout.major,
                            style = if (compactReadout) {
                                MaterialTheme.typography.displayMedium
                            } else {
                                ClockulaReadoutDefaults.Hero
                            },
                            // `Hero` already carries this; the compact branch
                            // falls back to a plain M3 style and needs it too,
                            // so both read as the same hero number (D12).
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Text(
                            text = readout.hundredths,
                            style = if (compactReadout) {
                                MaterialTheme.typography.headlineSmall
                            } else {
                                ClockulaReadoutDefaults.HeroFraction
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 6.dp),
                            maxLines = 1,
                        )
                    }
                }
            }

            StopwatchControls(
                mode = mode,
                canLap = canLap,
                onStart = onStart,
                onPause = onPause,
                onLap = onLap,
                onReset = onReset,
            )
        }
    }
}

@Composable
private fun MiuixMinuteRing(elapsed: Duration, mode: StopwatchState) {
    val track = MiuixTheme.colorScheme.dividerLine
    val accent = if (mode == StopwatchState.PAUSED) {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    } else {
        MiuixTheme.colorScheme.primary
    }
    val progress = if (mode == StopwatchState.IDLE) {
        0f
    } else {
        (elapsed.inWholeMilliseconds % 60_000L).toFloat() / 60_000f
    }
    Canvas(modifier = Modifier.fillMaxSize().clearAndSetSemantics { }) {
        val stroke = 4.dp.toPx()
        drawCircle(color = track, style = Stroke(width = stroke))
        if (progress > 0f) {
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = progress * 360f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
private fun MiuixStopwatchControls(
    mode: StopwatchState,
    canLap: Boolean,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
) {
    val lapLimit = stringResource(R.string.stopwatch_lap_limit)
    val primary = when (mode) {
        StopwatchState.RUNNING -> R.string.stopwatch_pause to onPause
        StopwatchState.PAUSED -> R.string.stopwatch_resume to onStart
        StopwatchState.IDLE -> R.string.stopwatch_start to onStart
    }
    val lapping = mode == StopwatchState.RUNNING
    val secondaryLabel = stringResource(
        if (lapping) R.string.stopwatch_lap else R.string.stopwatch_reset,
    )
    val secondaryAction = if (lapping) onLap else onReset
    val secondaryEnabled = !lapping || canLap

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (mode != StopwatchState.IDLE) {
            MiuixButton(
                onClick = secondaryAction,
                enabled = secondaryEnabled,
                colors = MiuixButtonDefaults.buttonColors(),
                minHeight = 48.dp,
                insideMargin = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .semantics { if (lapping && !canLap) contentDescription = lapLimit },
            ) {
                MiuixText(
                    text = secondaryLabel,
                    style = MiuixTheme.textStyles.button,
                    color = MiuixTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                )
            }
        }
        MiuixButton(
            onClick = primary.second,
            colors = MiuixButtonDefaults.buttonColorsPrimary(),
            minHeight = 48.dp,
            insideMargin = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
            modifier = Modifier.weight(1f),
        ) {
            MiuixText(
                text = stringResource(primary.first),
                style = MiuixTheme.textStyles.button,
                color = MiuixTheme.colorScheme.onPrimary,
                maxLines = 1,
            )
        }
    }
}

/** One full circle per minute, with the elapsed time remaining the accessible readout. */
@Composable
private fun MinuteRing(elapsed: Duration, mode: StopwatchState) {
    val track = MaterialTheme.colorScheme.outlineVariant
    val accent = if (mode == StopwatchState.PAUSED) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.primary
    }
    val progress = (elapsed.inWholeMilliseconds % 60_000L).toFloat() / 60_000f

    CircularWavyProgressIndicator(
        progress = { if (mode == StopwatchState.IDLE) 0f else progress },
        modifier = Modifier.fillMaxSize().clearAndSetSemantics { },
        color = accent,
        trackColor = track,
        wavelength = WavyProgressIndicatorDefaults.CircularWavelength * 2,
        waveSpeed = 0.dp,
    )
}

/**
 * Start · Pause/Lap · Resume/Reset (D13). The word "Stop" is deliberately not
 * used: in Clockula "Stop" already means "reset" — the timer's expired row and
 * the live pill both say so — and a Stop that paused would be the one
 * inconsistency in the app's verbs.
 *
 * An idle stopwatch offers **one** button: a Lap with nothing to lap and a
 * Reset with nothing to reset are dead controls. Reset is not offered while
 * running; the user pauses first, which is Google Clock's arrangement and the
 * reference `PLAN.md` §11 names.
 */
@Composable
private fun StopwatchControls(
    mode: StopwatchState,
    canLap: Boolean,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lapLimit = stringResource(R.string.stopwatch_lap_limit)
    val reduceMotion = rememberReduceMotion()
    val primary = when (mode) {
        StopwatchState.RUNNING -> R.string.stopwatch_pause to onPause
        StopwatchState.PAUSED -> R.string.stopwatch_resume to onStart
        StopwatchState.IDLE -> R.string.stopwatch_start to onStart
    }
    val primaryLabel = stringResource(primary.first)
    val primaryInteraction = remember { MutableInteractionSource() }
    val secondaryInteraction = remember { MutableInteractionSource() }
    val lapping = mode == StopwatchState.RUNNING
    val secondaryLabel = stringResource(
        if (lapping) R.string.stopwatch_lap else R.string.stopwatch_reset,
    )
    val secondaryAction = if (lapping) onLap else onReset
    val secondaryEnabled = !lapping || canLap

    // 官方 M3 Expressive ButtonGroup：支持按压宽度弹性联动（减弱动态效果下关闭扩展比例）。
    ButtonGroup(
        overflowIndicator = { menuState ->
            ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
        },
        expandedRatio = if (reduceMotion) 0f else ButtonGroupDefaults.ExpandedRatio,
        horizontalArrangement = ButtonGroupDefaults.HorizontalArrangement,
        modifier = modifier,
    ) {
        customItem(
            buttonGroupContent = {
                Button(
                    onClick = primary.second,
                    interactionSource = primaryInteraction,
                    modifier = Modifier
                        .animateWidth(primaryInteraction)
                        .pressMotion(primaryInteraction),
                ) {
                    Text(primaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            menuContent = { state ->
                DropdownMenuItem(
                    text = { Text(primaryLabel) },
                    onClick = {
                        primary.second()
                        state.dismiss()
                    },
                )
            },
        )

        if (mode != StopwatchState.IDLE) {
            customItem(
                buttonGroupContent = {
                    FilledTonalButton(
                        onClick = secondaryAction,
                        enabled = secondaryEnabled,
                        interactionSource = secondaryInteraction,
                        modifier = Modifier
                            .animateWidth(secondaryInteraction)
                            .pressMotion(secondaryInteraction)
                            .semantics { if (lapping && !canLap) contentDescription = lapLimit },
                    ) {
                        Text(secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                menuContent = { state ->
                    DropdownMenuItem(
                        text = { Text(secondaryLabel) },
                        enabled = secondaryEnabled,
                        onClick = {
                            secondaryAction()
                            state.dismiss()
                        },
                    )
                },
            )
        }
    }
}

/**
 * The same tonal step `TimerRow` uses to say "this one is live". No
 * `tertiaryContainer` anywhere: in this app that token means "finished and
 * asking for you", and a stopwatch never finishes (D24).
 */
@Composable
private fun containerFor(mode: StopwatchState): Color = when (mode) {
    StopwatchState.RUNNING -> MaterialTheme.colorScheme.surfaceContainerHigh
    StopwatchState.PAUSED, StopwatchState.IDLE -> MaterialTheme.colorScheme.surfaceContainer
}
