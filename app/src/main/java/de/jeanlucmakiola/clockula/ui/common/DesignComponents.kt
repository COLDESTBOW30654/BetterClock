package de.jeanlucmakiola.clockula.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.shell.liquid.InteractiveHighlight
import de.jeanlucmakiola.clockula.ui.theme.GlassRole
import de.jeanlucmakiola.clockula.ui.theme.LiquidOptics
import de.jeanlucmakiola.clockula.ui.theme.LocalAppBackdrop
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalLiquidGlass
import de.jeanlucmakiola.clockula.ui.theme.isLiquidGlassSupported
import de.jeanlucmakiola.clockula.ui.theme.liquidButtonHueOverlayColor
import de.jeanlucmakiola.clockula.ui.theme.liquidGlassSurface
import de.jeanlucmakiola.floret.identity.rememberReduceMotion
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults
import top.yukonga.miuix.kmp.basic.FloatingActionButton as MiuixFloatingActionButton
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.SmallTopAppBar as MiuixSmallTopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

/**
 * 自适应顶栏：
 * - `Miuix` 模式下使用 `SmallTopAppBar` + `AppIcons.arrowBack()`（仅在显式提供兄弟 [backdrop] 时启用液态玻璃）。
 * - `MD3` 模式下沿用 `TopAppBar`。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AdaptiveTopBar(
    title: String,
    modifier: Modifier = Modifier,
    backdrop: LayerBackdrop? = LocalAppBackdrop.current,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val glass = LocalLiquidGlass.current && backdrop != null
    val reduceMotion = rememberReduceMotion()
    if (isMiuix) {
        val barSurfaceModifier = if (glass) {
            modifier.liquidGlassSurface(
                shape = RectangleShape,
                role = GlassRole.TOP_BAR,
                enabled = true,
                reduceMotion = reduceMotion,
                backdrop = backdrop,
                baseColor = MiuixTheme.colorScheme.surface,
            )
        } else {
            modifier
        }
        MiuixSmallTopAppBar(
            title = title,
            modifier = barSurfaceModifier,
            color = if (glass) MiuixTheme.colorScheme.surface.copy(alpha = 0f) else MiuixTheme.colorScheme.surface,
            titleColor = MiuixTheme.colorScheme.onSurface,
            navigationIcon = {
                if (onBack != null) {
                    MiuixIconButton(onClick = onBack, modifier = Modifier.padding(start = 12.dp)) {
                        MiuixIcon(
                            imageVector = AppIcons.arrowBack(),
                            contentDescription = stringResource(R.string.settings_back),
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                }
            },
            actions = actions,
        )
    } else {
        TopAppBar(
            title = { Text(title) },
            modifier = modifier,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
            navigationIcon = {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = AppIcons.arrowBack(),
                            contentDescription = stringResource(R.string.settings_back),
                        )
                    }
                }
            },
            actions = actions,
        )
    }
}

/**
 * 自适应悬浮按钮：
 * - `Miuix` + 液态玻璃模式按上游 `Kyant0/AndroidLiquidGlass` `LiquidButton.kt` 规范实现：
 *   `Capsule()`、`vibrancy + blur(2.dp) + lens(12.dp, 24.dp)`、`BlendMode.Hue` 着色叠层、`InteractiveHighlight` 径向光晕与磁吸弹性缩放。
 * - `Miuix` 非玻璃模式使用原生 `MiuixFloatingActionButton`。
 * - `MD3` 模式沿用 `FloatingActionButton`。
 */
@Composable
internal fun AdaptiveFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: LayerBackdrop? = LocalAppBackdrop.current,
    content: @Composable () -> Unit,
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val glass = isMiuix && LocalLiquidGlass.current && backdrop != null && isLiquidGlassSupported()
    val reduceMotion = rememberReduceMotion()
    if (isMiuix) {
        if (glass && backdrop != null) {
            val primary = MiuixTheme.colorScheme.primary
            val onPrimary = MiuixTheme.colorScheme.onPrimary
            val isDark = MiuixTheme.colorScheme.background.luminance() < 0.4f
            val scope = rememberCoroutineScope()
            val highlight = remember(scope) { InteractiveHighlight(animationScope = scope) }
            val shape = Capsule()
            Box(
                modifier = modifier
                    .size(56.dp)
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
                        shadow = { Shadow(alpha = if (isDark) 0.42f else 0.20f) },
                        layerBlock = if (!reduceMotion) {
                            {
                                val w = size.width.coerceAtLeast(1f)
                                val h = size.height.coerceAtLeast(1f)
                                val progress = highlight.pressProgress
                                val scale = lerp(1f, 1f + 4f.dp.toPx() / h, progress)
                                val maxOffset = size.minDimension.coerceAtLeast(1f)
                                val offset = highlight.offset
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
                            drawRect(primary, blendMode = BlendMode.Hue)
                            drawRect(liquidButtonHueOverlayColor(primary))
                        },
                    )
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    )
                    .then(highlight.modifier)
                    .then(highlight.gestureModifier),
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides onPrimary) {
                    content()
                }
            }
        } else {
            MiuixFloatingActionButton(
                onClick = onClick,
                modifier = modifier,
                containerColor = MiuixTheme.colorScheme.primary,
                content = {
                    CompositionLocalProvider(LocalContentColor provides MiuixTheme.colorScheme.onPrimary) {
                        content()
                    }
                },
            )
        }
    } else {
        FloatingActionButton(
            onClick = onClick,
            modifier = modifier,
            content = content,
        )
    }
}

/** 自适应圆角分组卡片。 */
@Composable
internal fun AdaptiveCard(
    modifier: Modifier = Modifier,
    insideMargin: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixCard(
            modifier = modifier,
            cornerRadius = MiuixCardDefaults.CornerRadius,
            insideMargin = insideMargin,
            content = content,
        )
    } else {
        Card(
            modifier = modifier,
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(
                modifier = Modifier.padding(insideMargin),
                content = content,
            )
        }
    }
}

/**
 * 自适应确认/提示对话框：Miuix 模式下使用原生 `WindowDialog`。
 * 注意：弹窗位于独立 Window 中，不可跨窗口采样主 Activity 的 `LayerBackdrop`。
 */
@Composable
internal fun AdaptiveDialog(
    show: Boolean,
    title: String,
    summary: String? = null,
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit = {
        AdaptiveTextButton(
            text = stringResource(R.string.settings_check_updates_close),
            onClick = onDismissRequest,
            primary = true,
        )
    },
    dismissButton: (@Composable () -> Unit)? = null,
    content: (@Composable () -> Unit)? = null,
) {
    if (!show) return
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        WindowDialog(
            show = true,
            title = title,
            summary = summary,
            onDismissRequest = onDismissRequest,
            backgroundColor = MiuixTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                content?.invoke()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    } else {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            title = { Text(title) },
            text = if (summary != null || content != null) {
                {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (summary != null) Text(summary)
                        content?.invoke()
                    }
                }
            } else {
                null
            },
            dismissButton = dismissButton,
            confirmButton = confirmButton,
        )
    }
}
