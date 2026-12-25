package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.domain.timer.TimerMode
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.common.MiuixHorizontalInset
import de.jeanlucmakiola.clockula.ui.common.pressMotion
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.miuixTimerReadoutStyle
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedSurface
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.identity.animateContentSizeMotion
import de.jeanlucmakiola.floret.identity.byDensity
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator as MiuixLinearProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults as MiuixProgressDefaults
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.time.Duration.Companion.minutes

/**
 * One timer as a standalone card, exactly as [de.jeanlucmakiola.clockula.ui.alarms.AlarmRow]
 * is: `Position.Alone`, never grouped into a connected block with its
 * neighbours, so each timer reads as its own object in the list rather than
 * rows of a table.
 *
 * The progress indicator's **amplitude is the state** — the default wave while
 * the timer runs, flat while it is paused or finished. That is
 * `docs/PLAN.md` §8's "refinement comes from shape, colour, space and motion,
 * never from enlarging text", and timer progress is one of the three places §8
 * sanctions a showpiece (D29).
 *
 * The top-right delete button asks nothing first: the list's chip offers
 * an Undo that puts the timer back still counting, which covers the slip a
 * dialog would without slowing every delete the user meant.
 */
@Composable
internal fun TimerRow(
    row: TimerRowState,
    onOpen: () -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onAddMinute: () -> Unit,
    onSubtractMinute: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val openDescription = stringResource(R.string.timer_row_open)
    val readout = readoutOf(row)
    var adjustmentMinutes by remember(row.id) { mutableIntStateOf(0) }
    var adjustmentSerial by remember(row.id) { mutableIntStateOf(0) }
    val animatedProgress by animateFloatAsState(
        targetValue = row.progress,
        animationSpec = tween(durationMillis = 1_000, easing = LinearEasing),
        label = "timer progress",
    )
    LaunchedEffect(adjustmentSerial) {
        if (adjustmentSerial > 0) {
            delay(1_500)
            adjustmentMinutes = 0
        }
    }
    fun adjust(direction: Int, action: () -> Unit) {
        action()
        adjustmentMinutes += direction
        adjustmentSerial++
    }
    // "%1$s left" is a sentence only while something is left: an expired timer
    // reads "Finished", and "Finished left" is not a readout. The card's own
    // text is otherwise announced as it stands.
    val readoutDescription = when (row.mode) {
        TimerMode.EXPIRED -> readout
        else -> stringResource(R.string.timer_row_progress, readout)
    }
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val deleteDescription = stringResource(R.string.timer_editor_delete)
    if (isMiuix) {
        val cardColor = when (row.mode) {
            TimerMode.EXPIRED -> MiuixTheme.colorScheme.tertiaryContainer
            TimerMode.PAUSED, TimerMode.IDLE -> MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f)
            TimerMode.RUNNING -> MiuixTheme.colorScheme.surfaceContainer
        }
        val textTint = if (row.mode == TimerMode.EXPIRED) {
            MiuixTheme.colorScheme.onTertiaryContainer
        } else {
            MiuixTheme.colorScheme.onSurface
        }
        MiuixCard(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = MiuixHorizontalInset)
                .semantics { onClick(label = openDescription, action = null) },
            cornerRadius = MiuixCardDefaults.CornerRadius,
            colors = MiuixCardDefaults.defaultColors(color = cardColor),
            onClick = onOpen,
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = byDensity(16.dp, 10.dp)),
                    verticalArrangement = Arrangement.spacedBy(byDensity(12.dp, 8.dp)),
                ) {
                    if (row.label.isNotBlank()) {
                        MiuixText(
                            text = row.label,
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(end = DeleteButtonSize + 12.dp),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().animateContentSizeMotion(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MiuixText(
                            text = readout,
                            style = miuixTimerReadoutStyle(),
                            color = textTint,
                            modifier = Modifier.semantics { contentDescription = readoutDescription },
                        )
                        AnimatedContent(
                            targetState = adjustmentMinutes,
                            transitionSpec = {
                                (fadeIn(tween(180)) + scaleIn(initialScale = 0.8f)) togetherWith
                                    fadeOut(tween(120))
                            },
                            label = "timer minute adjustment",
                        ) { feedback ->
                            if (feedback != 0) {
                                MiuixText(
                                    text = stringResource(
                                        if (feedback > 0) R.string.timer_adjustment_added
                                        else R.string.timer_adjustment_removed,
                                        kotlin.math.abs(feedback),
                                    ),
                                    style = MiuixTheme.textStyles.subtitle,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                    MiuixLinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        progress = animatedProgress,
                        colors = MiuixProgressDefaults.progressIndicatorColors(
                            foregroundColor = if (row.mode == TimerMode.EXPIRED) {
                                MiuixTheme.colorScheme.onTertiaryContainer
                            } else {
                                MiuixTheme.colorScheme.primary
                            },
                        ),
                        height = 6.dp,
                    )
                    MiuixTimerControls(
                        mode = row.mode,
                        canSubtract = row.remaining > 1.minutes,
                        onStart = onStart,
                        onPause = onPause,
                        onReset = onReset,
                        onAddMinute = { adjust(1, onAddMinute) },
                        onSubtractMinute = { adjust(-1, onSubtractMinute) },
                    )
                }
                MiuixIconButton(
                    onClick = onDelete,
                    backgroundColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                    minWidth = DeleteButtonSize,
                    minHeight = DeleteButtonSize,
                    cornerRadius = DeleteButtonSize / 2,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 12.dp, end = 12.dp),
                ) {
                    MiuixIcon(
                        imageVector = AppIcons.close(),
                        contentDescription = deleteDescription,
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.size(DeleteIconSize),
                    )
                }
            }
        }
        return
    }
    GroupedSurface(
        position = Position.Alone,
        modifier = modifier
            .padding(horizontal = GroupedListInset)
            // The *purpose of the tap*, not a description of the card: a
            // `contentDescription` here would be read instead of the card's own
            // text, and the one thing a user needs from a list of timers — which
            // timer this is — would never be announced. `action = null` labels
            // the click the surface already installs.
            .semantics { onClick(label = openDescription, action = null) },
        onClick = onOpen,
        color = containerFor(row.mode),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = byDensity(16.dp, 10.dp)),
                verticalArrangement = Arrangement.spacedBy(byDensity(12.dp, 8.dp)),
            ) {
                if (row.label.isNotBlank()) {
                    Text(
                        text = row.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        // The delete button sits over this corner; the label
                        // never grows wide enough to reach it, but the trailing
                        // padding keeps the two from ever touching.
                        modifier = Modifier.padding(end = DeleteButtonSize + 12.dp),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().animateContentSizeMotion(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = readout,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = contentColorFor(containerFor(row.mode)),
                        modifier = Modifier.semantics { contentDescription = readoutDescription },
                    )
                    AnimatedContent(
                        targetState = adjustmentMinutes,
                        transitionSpec = {
                            (fadeIn(tween(180)) + scaleIn(initialScale = 0.8f)) togetherWith
                                fadeOut(tween(120))
                        },
                        label = "timer minute adjustment",
                    ) { feedback ->
                        if (feedback != 0) {
                            Text(
                                text = stringResource(
                                    if (feedback > 0) R.string.timer_adjustment_added
                                    else R.string.timer_adjustment_removed,
                                    kotlin.math.abs(feedback),
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                LinearWavyProgressIndicator(
                    progress = { animatedProgress },
                    amplitude = if (row.mode == TimerMode.RUNNING) {
                        WavyProgressIndicatorDefaults.indicatorAmplitude
                    } else {
                        FLAT
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                TimerControls(
                    mode = row.mode,
                    canSubtract = row.remaining > 1.minutes,
                    onStart = onStart,
                    onPause = onPause,
                    onReset = onReset,
                    onAddMinute = { adjust(1, onAddMinute) },
                    onSubtractMinute = { adjust(-1, onSubtractMinute) },
                )
            }

            FilledTonalIconButton(
                onClick = onDelete,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    // Flush against the card's own corner, the button's square
                    // bounds would sit partly under the rounded clip; this
                    // inset keeps it visually inside the card.
                    .padding(top = 12.dp, end = 12.dp)
                    .size(DeleteButtonSize),
            ) {
                Icon(
                    imageVector = AppIcons.close(),
                    contentDescription = deleteDescription,
                    modifier = Modifier.size(DeleteIconSize),
                )
            }
        }
    }
}

/** Small enough to read as a corner glyph, not a second action row. */
private val DeleteButtonSize = 32.dp
private val DeleteIconSize = 18.dp

/**
 * The timer's controls in four fixed slots that never move or resize (#36):
 * Stop, the smallest and furthest left so a stray thumb is least likely to
 * reach it; the Start / Pause / Resume pill beside it; and −1 / +1 min as a
 * connected pair on the right, where a timer is adjusted most. Stop and the
 * pill take the left half, the pair the right.
 *
 * A slot that does nothing in the current state is disabled rather than
 * hidden, so nothing shifts when the state changes. A finished timer's pill
 * restarts it from its set length, and its Stop is filled so the one thing a
 * ringing card needs stands out.
 */
@Composable
private fun TimerControls(
    mode: TimerMode,
    canSubtract: Boolean,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onAddMinute: () -> Unit,
    onSubtractMinute: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (pillLabel, pillAction) = when (mode) {
        TimerMode.RUNNING -> R.string.timer_pause to onPause
        TimerMode.PAUSED -> R.string.timer_resume to onStart
        TimerMode.EXPIRED -> R.string.timer_restart to onStart
        TimerMode.IDLE -> R.string.timer_start to onStart
    }
    val counting = mode == TimerMode.RUNNING || mode == TimerMode.PAUSED

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StopButton(
                emphasized = mode == TimerMode.EXPIRED,
                enabled = mode != TimerMode.IDLE,
                onClick = onReset,
            )
            val interaction = remember { MutableInteractionSource() }
            FilledTonalButton(
                onClick = pillAction,
                interactionSource = interaction,
                contentPadding = ButtonDefaults.SmallContentPadding,
                modifier = Modifier.weight(1f).pressMotion(interaction),
            ) {
                FittedLabel(stringResource(pillLabel))
            }
        }
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            AdjustButton(
                label = R.string.timer_subtract_minute,
                shape = ButtonGroupDefaults.connectedLeadingButtonShape,
                enabled = counting && canSubtract,
                onClick = onSubtractMinute,
                modifier = Modifier.weight(1f),
            )
            AdjustButton(
                label = R.string.timer_add_minute,
                shape = ButtonGroupDefaults.connectedTrailingButtonShape,
                // The engine ignores +1 on an idle timer: there is no countdown to lengthen.
                enabled = mode != TimerMode.IDLE,
                onClick = onAddMinute,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** The smallest control: a circle, filled only while the timer is ringing. */
@Composable
private fun StopButton(emphasized: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val description = stringResource(R.string.timer_stop)
    val interaction = remember { MutableInteractionSource() }
    val buttonModifier = Modifier.size(StopButtonSize).pressMotion(interaction)
    if (emphasized) {
        FilledIconButton(onClick = onClick, enabled = enabled, interactionSource = interaction, modifier = buttonModifier) {
            Icon(AppIcons.stop(), contentDescription = description)
        }
    } else {
        FilledTonalIconButton(onClick = onClick, enabled = enabled, interactionSource = interaction, modifier = buttonModifier) {
            Icon(AppIcons.stop(), contentDescription = description)
        }
    }
}

@Composable
private fun MiuixTimerControls(
    mode: TimerMode,
    canSubtract: Boolean,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onAddMinute: () -> Unit,
    onSubtractMinute: () -> Unit,
) {
    val (pillLabel, pillAction) = when (mode) {
        TimerMode.RUNNING -> R.string.timer_pause to onPause
        TimerMode.PAUSED -> R.string.timer_resume to onStart
        TimerMode.EXPIRED -> R.string.timer_restart to onStart
        TimerMode.IDLE -> R.string.timer_start to onStart
    }
    val counting = mode == TimerMode.RUNNING || mode == TimerMode.PAUSED
    val primary = mode == TimerMode.EXPIRED || mode == TimerMode.IDLE || mode == TimerMode.PAUSED
    val stopBg = if (mode == TimerMode.EXPIRED) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.secondaryContainer
    }
    val stopTint = if (mode == TimerMode.EXPIRED) {
        MiuixTheme.colorScheme.onPrimary
    } else {
        MiuixTheme.colorScheme.onSecondaryContainer
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiuixIconButton(
            onClick = onReset,
            enabled = mode != TimerMode.IDLE,
            backgroundColor = stopBg,
            minWidth = StopButtonSize,
            minHeight = StopButtonSize,
            cornerRadius = StopButtonSize / 2,
        ) {
            MiuixIcon(
                imageVector = AppIcons.stop(),
                contentDescription = stringResource(R.string.timer_stop),
                tint = stopTint,
                modifier = Modifier.size(18.dp),
            )
        }
        MiuixButton(
            onClick = pillAction,
            colors = if (primary) MiuixButtonDefaults.buttonColorsPrimary() else MiuixButtonDefaults.buttonColors(),
            minHeight = StopButtonSize,
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.weight(1.2f),
        ) {
            MiuixText(
                text = stringResource(pillLabel),
                style = MiuixTheme.textStyles.button,
                color = if (primary) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
            )
        }
        MiuixButton(
            onClick = onSubtractMinute,
            enabled = counting && canSubtract,
            colors = MiuixButtonDefaults.buttonColors(),
            minHeight = StopButtonSize,
            insideMargin = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier.weight(0.9f),
        ) {
            MiuixText(
                text = stringResource(R.string.timer_subtract_minute),
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
            )
        }
        MiuixButton(
            onClick = onAddMinute,
            enabled = mode != TimerMode.IDLE,
            colors = MiuixButtonDefaults.buttonColors(),
            minHeight = StopButtonSize,
            insideMargin = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier.weight(0.9f),
        ) {
            MiuixText(
                text = stringResource(R.string.timer_add_minute),
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
            )
        }
    }
}

/** One half of the −1 / +1 min pair. */
@Composable
private fun AdjustButton(
    label: Int,
    shape: Shape,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        interactionSource = interaction,
        contentPadding = ButtonDefaults.SmallContentPadding,
        modifier = modifier.pressMotion(interaction),
    ) {
        FittedLabel(stringResource(label))
    }
}

/**
 * A button label that shrinks rather than truncating: the slots have a fixed
 * width, and at a large font scale "Resume" or "−1 min" would otherwise end
 * in an ellipsis that can't be read.
 */
@Composable
private fun FittedLabel(text: String) {
    val size = LocalTextStyle.current.fontSize
    Text(
        text = text,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = MinLabelSize, maxFontSize = size),
    )
}

private val MinLabelSize = 9.sp

/** The height of the row's buttons, so Stop is a true circle beside them. */
private val StopButtonSize = 40.dp

/**
 * An expired card is `tertiaryContainer` — exactly the token M4's live pill
 * already uses for an expired timer, so the two surfaces agree. A running one
 * is the kit's own default, and a paused one is dimmed by the same rule that
 * dims a switched-off alarm.
 */
@Composable
private fun containerFor(mode: TimerMode): Color = when (mode) {
    TimerMode.EXPIRED -> MaterialTheme.colorScheme.tertiaryContainer
    TimerMode.PAUSED, TimerMode.IDLE -> MaterialTheme.colorScheme.surfaceContainer
    TimerMode.RUNNING -> MaterialTheme.colorScheme.surfaceContainerHigh
}

/** "Finished" says more than 0:00 does; everything else is the countdown. */
@Composable
private fun readoutOf(row: TimerRowState): String = when (row.mode) {
    TimerMode.EXPIRED -> stringResource(R.string.timer_finished)
    else -> ClockFormat.countdown(row.remaining)
}

/** A paused or finished timer's bar does not wave: the amplitude *is* the state. */
private val FLAT: (Float) -> Float = { 0f }
