package de.jeanlucmakiola.clockula.ui.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtMost
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.domain.live.LivePillMode
import de.jeanlucmakiola.clockula.domain.live.LivePillState
import de.jeanlucmakiola.clockula.domain.live.LivePillSubject
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.shell.liquid.InteractiveHighlight
import de.jeanlucmakiola.clockula.ui.theme.LiquidOptics
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalLiquidGlass
import de.jeanlucmakiola.clockula.ui.theme.isLiquidGlassSupported
import de.jeanlucmakiola.clockula.ui.theme.liquidBarContainerColor
import de.jeanlucmakiola.clockula.ui.theme.liquidButtonHueOverlayColor
import de.jeanlucmakiola.clockula.ui.theme.liquidRimBorderColor
import de.jeanlucmakiola.clockula.ui.theme.miuixTabularSubtitleStyle
import de.jeanlucmakiola.floret.identity.animateContentSizeMotion
import de.jeanlucmakiola.floret.identity.rememberReduceMotion
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

/**
 * 跨标签页运行态胶囊：
 * - `Miuix` 液态玻璃模式按上游 `Kyant0/AndroidLiquidGlass` `LiquidButton.kt` 规范实现：
 *   `Capsule()`、`vibrancy + blur(2.dp) + lens(12.dp, 24.dp, chromaticAberration = true)`、
 *   `InteractiveHighlight` AGSL 径向光晕与 `tanh` 磁吸弹性微移缩放。
 * - `Miuix` 非玻璃模式使用干净原生胶囊 + Miuix 控件与 `AppIcons`。
 * - `MD3` 模式沿用原有 `Surface` / `FilledTonalIconButton`。
 */
@Composable
internal fun LivePill(
    state: LivePillState?,
    onPrimaryAction: (LivePillState) -> Unit,
    onStop: (LivePillState) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: LayerBackdrop? = null,
) {
    var shown by remember { mutableStateOf<LivePillState?>(null) }
    if (state != null) shown = state

    val spatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val origin = TransformOrigin(0.5f, 1f)
    AnimatedVisibility(
        visible = state != null,
        enter = scaleIn(spatial, initialScale = 0.8f, transformOrigin = origin) + fadeIn(effects),
        exit = scaleOut(effects, targetScale = 0.9f, transformOrigin = origin) + fadeOut(effects),
        modifier = modifier,
    ) {
        shown?.let { PillBody(it, state != null, onPrimaryAction, onStop, backdrop) }
    }
}

@Composable
private fun PillBody(
    state: LivePillState,
    live: Boolean,
    onPrimaryAction: (LivePillState) -> Unit,
    onStop: (LivePillState) -> Unit,
    backdrop: LayerBackdrop?,
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val glass = isMiuix && LocalLiquidGlass.current && backdrop != null && isLiquidGlassSupported()
    val reduceMotion = rememberReduceMotion()

    if (isMiuix) {
        MiuixPillBody(
            state = state,
            live = live,
            glass = glass,
            reduceMotion = reduceMotion,
            backdrop = backdrop,
            onPrimaryAction = onPrimaryAction,
            onStop = onStop,
        )
        return
    }

    val color = if (state.mode == LivePillMode.EXPIRED) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Surface(
        color = color,
        contentColor = contentColorFor(color),
        shape = CircleShape,
        modifier = Modifier
            .height(ShellDefaults.LivePillHeight)
            .animateContentSizeMotion(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 20.dp, end = 8.dp),
        ) {
            Icon(state.subject.icon(), contentDescription = null)
            val spoken = state.spokenValue()
            Text(
                text = state.readout(),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
            )
            if (state.otherActiveTimers > 0) {
                Text(
                    text = pluralStringResource(
                        R.plurals.live_pill_more_timers,
                        state.otherActiveTimers,
                        state.otherActiveTimers,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.canPause) {
                val resume = state.mode == LivePillMode.PAUSED
                FilledTonalIconButton(onClick = { if (live) onPrimaryAction(state) }, enabled = live) {
                    Icon(
                        imageVector = if (resume) AppIcons.play() else AppIcons.pause(),
                        contentDescription = stringResource(
                            if (resume) R.string.live_pill_resume else R.string.live_pill_pause,
                        ),
                    )
                }
            }
            FilledTonalIconButton(onClick = { if (live) onStop(state) }, enabled = live) {
                Icon(
                    imageVector = AppIcons.stop(),
                    contentDescription = stringResource(R.string.live_pill_stop),
                )
            }
        }
    }
}

@Composable
private fun MiuixPillBody(
    state: LivePillState,
    live: Boolean,
    glass: Boolean,
    reduceMotion: Boolean,
    backdrop: LayerBackdrop?,
    onPrimaryAction: (LivePillState) -> Unit,
    onStop: (LivePillState) -> Unit,
) {
    val isDark = MiuixTheme.colorScheme.surfaceContainerHigh.luminance() < 0.4f
    val expired = state.mode == LivePillMode.EXPIRED
    val baseColor = if (expired) {
        MiuixTheme.colorScheme.tertiaryContainer
    } else {
        MiuixTheme.colorScheme.surfaceContainerHigh
    }
    val contentTint = if (expired) {
        MiuixTheme.colorScheme.onTertiaryContainer
    } else {
        MiuixTheme.colorScheme.onSurface
    }
    val scope = rememberCoroutineScope()
    val interactiveHighlight = remember(scope) { InteractiveHighlight(animationScope = scope) }
    val shape = Capsule()
    val glassContainer = liquidBarContainerColor(isDark)
    val rimColor = liquidRimBorderColor(isDark)

    val containerModifier = if (glass && backdrop != null) {
        Modifier
            .height(ShellDefaults.LivePillHeight)
            .animateContentSizeMotion()
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    blur(LiquidOptics.BUTTON_BLUR_DP.dp.toPx())
                    if (!reduceMotion) {
                        val maxAllowed = (size.minDimension / 2f).coerceAtLeast(0f)
                        val h = LiquidOptics.BUTTON_LENS_HEIGHT_DP.dp.toPx().coerceAtMost(maxAllowed)
                        val a = LiquidOptics.BUTTON_LENS_AMOUNT_DP.dp.toPx().coerceAtMost(maxAllowed)
                        if (h > 0f && a > 0f) {
                            lens(
                                refractionHeight = h,
                                refractionAmount = a,
                                depthEffect = true,
                                chromaticAberration = true,
                            )
                        }
                    }
                },
                highlight = { Highlight.Default },
                shadow = { Shadow(alpha = if (isDark) 0.42f else 0.16f) },
                layerBlock = if (!reduceMotion) {
                    {
                        val w = size.width.coerceAtLeast(1f)
                        val h = size.height.coerceAtLeast(1f)
                        val progress = interactiveHighlight.pressProgress
                        val scale = lerp(1f, 1f + 4f.dp.toPx() / h, progress)
                        val maxOffset = size.minDimension.coerceAtLeast(1f)
                        val offset = interactiveHighlight.offset
                        translationX = maxOffset * tanh(0.05f * offset.x / maxOffset)
                        translationY = maxOffset * tanh(0.05f * offset.y / maxOffset)
                        val maxDragScale = 4f.dp.toPx() / h
                        val angle = atan2(offset.y, offset.x)
                        scaleX = scale + maxDragScale * abs(cos(angle) * offset.x / size.maxDimension.coerceAtLeast(1f)) * (w / h).fastCoerceAtMost(1f)
                        scaleY = scale + maxDragScale * abs(sin(angle) * offset.y / size.maxDimension.coerceAtLeast(1f)) * (h / w).fastCoerceAtMost(1f)
                    }
                } else {
                    null
                },
                onDrawSurface = {
                    if (expired) {
                        drawRect(baseColor, blendMode = BlendMode.Hue)
                        drawRect(liquidButtonHueOverlayColor(baseColor))
                    } else {
                        drawRect(glassContainer)
                    }
                },
            )
            .border(width = 0.75.dp, color = rimColor, shape = shape)
            .then(interactiveHighlight.modifier)
            .then(interactiveHighlight.gestureModifier)
    } else {
        Modifier
            .height(ShellDefaults.LivePillHeight)
            .animateContentSizeMotion()
            .clip(shape)
            .background(baseColor, shape)
            .border(
                width = 0.75.dp,
                color = MiuixTheme.colorScheme.outline.copy(alpha = 0.14f),
                shape = shape,
            )
    }

    val buttonBg = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = containerModifier.padding(start = 18.dp, end = 8.dp),
    ) {
        MiuixIcon(
            imageVector = state.subject.icon(),
            contentDescription = null,
            tint = contentTint,
            modifier = Modifier.size(20.dp),
        )
        val spoken = state.spokenValue()
        MiuixText(
            text = state.readout(),
            style = miuixTabularSubtitleStyle(),
            color = contentTint,
            modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
        )
        if (state.otherActiveTimers > 0) {
            MiuixText(
                text = pluralStringResource(
                    R.plurals.live_pill_more_timers,
                    state.otherActiveTimers,
                    state.otherActiveTimers,
                ),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        if (state.canPause) {
            val resume = state.mode == LivePillMode.PAUSED
            MiuixIconButton(
                onClick = { if (live) onPrimaryAction(state) },
                enabled = live,
                backgroundColor = buttonBg,
                minHeight = 36.dp,
                minWidth = 36.dp,
                cornerRadius = 18.dp,
            ) {
                MiuixIcon(
                    imageVector = if (resume) AppIcons.play() else AppIcons.pause(),
                    contentDescription = stringResource(
                        if (resume) R.string.live_pill_resume else R.string.live_pill_pause,
                    ),
                    tint = contentTint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        MiuixIconButton(
            onClick = { if (live) onStop(state) },
            enabled = live,
            backgroundColor = buttonBg,
            minHeight = 36.dp,
            minWidth = 36.dp,
            cornerRadius = 18.dp,
        ) {
            MiuixIcon(
                imageVector = AppIcons.stop(),
                contentDescription = stringResource(R.string.live_pill_stop),
                tint = contentTint,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun LivePillState.readout(): String = when (subject) {
    is LivePillSubject.TimerSubject -> if (mode == LivePillMode.EXPIRED) {
        stringResource(R.string.timer_finished)
    } else {
        ClockFormat.countdown(value)
    }
    LivePillSubject.StopwatchSubject -> ClockFormat.elapsed(value)
}

@Composable
private fun LivePillState.spokenValue(): String {
    val reading = readout()
    return when (val subject = subject) {
        is LivePillSubject.TimerSubject -> {
            val label = subject.label.ifBlank { stringResource(R.string.live_pill_timer_untitled) }
            when (mode) {
                LivePillMode.RUNNING ->
                    stringResource(R.string.live_pill_timer_running, label, reading)
                LivePillMode.PAUSED ->
                    stringResource(R.string.live_pill_timer_paused, label, reading)
                LivePillMode.EXPIRED ->
                    stringResource(R.string.live_pill_timer_expired, label)
            }
        }
        LivePillSubject.StopwatchSubject -> when (mode) {
            LivePillMode.RUNNING -> stringResource(R.string.live_pill_stopwatch_running, reading)
            else -> stringResource(R.string.live_pill_stopwatch_paused, reading)
        }
    }
}

@Composable
private fun LivePillSubject.icon(): ImageVector = when (this) {
    is LivePillSubject.TimerSubject -> AppIcons.timer(selected = true)
    LivePillSubject.StopwatchSubject -> AppIcons.stopwatch(selected = true)
}
