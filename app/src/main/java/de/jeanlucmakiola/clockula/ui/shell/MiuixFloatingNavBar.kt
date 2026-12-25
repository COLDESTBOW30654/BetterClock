package de.jeanlucmakiola.clockula.ui.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import de.jeanlucmakiola.clockula.ui.shell.liquid.DampedDragAnimation
import de.jeanlucmakiola.clockula.ui.shell.liquid.InteractiveHighlight
import de.jeanlucmakiola.clockula.ui.theme.LiquidOptics
import de.jeanlucmakiola.clockula.ui.theme.LocalLiquidGlass
import de.jeanlucmakiola.clockula.ui.theme.isLiquidGlassSupported
import de.jeanlucmakiola.clockula.ui.theme.liquidBarContainerColor
import de.jeanlucmakiola.clockula.ui.theme.liquidDropletPressedTint
import de.jeanlucmakiola.clockula.ui.theme.liquidDropletRestTint
import de.jeanlucmakiola.clockula.ui.theme.miuixFloatingBarBackground
import de.jeanlucmakiola.floret.identity.rememberReduceMotion
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 悬浮胶囊底部导航栏尺寸常量（对齐上游 `LiquidBottomTabs.kt`）。 */
internal object FloatingNavBarDefaults {
    val BarHeight = 64.dp
    val DropletHeight = 56.dp
    val HorizontalMargin = 16.dp
    val BottomMargin = 12.dp
    val TotalInset = BarHeight + BottomMargin + 8.dp
}

private val LocalLiquidTabScale = staticCompositionLocalOf { { 1f } }

/**
 * Miuix 模式悬浮胶囊底部导航栏：
 * - 开启液态玻璃（且 API 33+）时完整复刻 `Kyant0/AndroidLiquidGlass` (`kmp` 分支) `LiquidBottomTabs.kt`：
 *   1. 底层玻璃胶囊：`vibrancy()` + `blur(8.dp)` + `lens(24.dp, 24.dp)` + `InteractiveHighlight` AGSL 径向高光 + `panelOffset` 边缘阻尼；
 *   2. 隐藏放大着色层 `tabsBackdrop`：`ColorFilter.tint(primary)` + 按压放大 `1.2x`，供液滴真实放大折射下方图标文字；
 *   3. 滑移液态液滴：`rememberCombinedBackdrop(backdrop, tabsBackdrop)` + 静止态轻度透镜无缝插值至按压态溢高膨胀（`78/56`）、速度驱动果冻拉伸压缩与色散折射。
 * - 关闭液态玻璃或 API ≤ 32 时回退至干净的原生 Miuix 胶囊底栏。
 */
@Composable
internal fun MiuixFloatingNavBar(
    destinations: List<ClockulaDestination>,
    selected: ClockulaDestination,
    backdrop: LayerBackdrop?,
    onSelect: (ClockulaDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlass.current && backdrop != null && isLiquidGlassSupported()
    val reduceMotion = rememberReduceMotion()
    val isDark = miuixFloatingBarBackground().luminance() < 0.4f
    val count = destinations.size.coerceAtLeast(1)
    val selectedIndex = destinations.indexOf(selected).coerceAtLeast(0)

    if (!glass || backdrop == null) {
        FallbackMiuixFloatingNavBar(
            destinations = destinations,
            selected = selected,
            onSelect = onSelect,
            modifier = modifier,
        )
        return
    }

    val containerColor = liquidBarContainerColor(isDark)
    val restTint = liquidDropletRestTint(isDark)
    val pressedTint = liquidDropletPressedTint()
    val accentColor = MiuixTheme.colorScheme.primary
    val currentOnSelect by rememberUpdatedState(onSelect)
    val tabsBackdrop = rememberLayerBackdrop()
    val combinedBackdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = FloatingNavBarDefaults.HorizontalMargin),
        contentAlignment = Alignment.CenterStart,
    ) {
        val density = LocalDensity.current
        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val barHorizontalPaddingPx = with(density) { 8f.dp.toPx() }
        val maxShiftPx = with(density) { LiquidOptics.MAX_PANEL_SHIFT_DP.dp.toPx() }
        val tabWidth = ((constraints.maxWidth.toFloat() - barHorizontalPaddingPx) / count).coerceAtLeast(1f)

        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density, reduceMotion) {
            derivedStateOf {
                LiquidOptics.computePanelOffsetPx(
                    dragOffsetPx = offsetAnimation.value,
                    maxWidthPx = constraints.maxWidth.toFloat(),
                    maxShiftPx = maxShiftPx,
                    reduceMotion = reduceMotion,
                )
            }
        }

        val animationScope = rememberCoroutineScope()
        var currentIndex by remember { mutableIntStateOf(selectedIndex) }
        val dampedDragAnimation = remember(animationScope, count, reduceMotion) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedIndex.toFloat(),
                valueRange = 0f..(count - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = if (reduceMotion) 1f else LiquidOptics.PRESSED_DROPLET_SCALE,
                onDragStarted = {},
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, count - 1)
                    currentIndex = targetIndex
                    if (reduceMotion) snapValue(targetIndex.toFloat()) else animateToValue(targetIndex.toFloat())
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                    }
                },
                onDrag = { _, dragAmount ->
                    val next = (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
                        .fastCoerceIn(0f, (count - 1).toFloat())
                    if (reduceMotion) snapValue(next) else updateValue(next)
                    if (!reduceMotion) {
                        animationScope.launch {
                            offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                        }
                    }
                },
            )
        }

        LaunchedEffect(selectedIndex) {
            currentIndex = selectedIndex
            if (reduceMotion) {
                dampedDragAnimation.snapValue(selectedIndex.toFloat())
            } else {
                dampedDragAnimation.animateToValue(selectedIndex.toFloat())
            }
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    val dest = destinations.getOrNull(index) ?: return@collectLatest
                    currentOnSelect(dest)
                }
        }

        val interactiveHighlight = remember(animationScope) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    val x = if (isLtr) {
                        (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                    } else {
                        size.width - (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                    }
                    Offset(x, size.height / 2f)
                },
            )
        }

        val tabScaleProvider = remember(dampedDragAnimation, reduceMotion) {
            {
                if (reduceMotion) 1f else lerp(1f, LiquidOptics.TAB_PRESS_SCALE, dampedDragAnimation.pressProgress)
            }
        }

        // 第 1 层：主液态玻璃胶囊底栏
        Row(
            modifier = Modifier
                .graphicsLayer { translationX = panelOffset }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { Capsule() },
                    effects = {
                        vibrancy()
                        blur(LiquidOptics.BAR_BLUR_DP.dp.toPx())
                        if (!reduceMotion) {
                            val maxAllowed = (size.minDimension / 2f).coerceAtLeast(0f)
                            val h = LiquidOptics.BAR_LENS_HEIGHT_DP.dp.toPx().coerceAtMost(maxAllowed)
                            val a = LiquidOptics.BAR_LENS_AMOUNT_DP.dp.toPx().coerceAtMost(maxAllowed)
                            if (h > 0f && a > 0f) {
                                lens(refractionHeight = h, refractionAmount = a, depthEffect = true)
                            }
                        }
                    },
                    layerBlock = if (!reduceMotion) {
                        {
                            val progress = dampedDragAnimation.pressProgress
                            val scale = lerp(1f, 1f + 16f.dp.toPx() / size.width.coerceAtLeast(1f), progress)
                            scaleX = scale
                            scaleY = scale
                        }
                    } else {
                        null
                    },
                    onDrawSurface = { drawRect(containerColor) },
                )
                .then(interactiveHighlight.modifier)
                .height(FloatingNavBarDefaults.BarHeight)
                .fillMaxWidth()
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            destinations.forEachIndexed { idx, destination ->
                val isSelected = idx == currentIndex
                val contentTint by animateColorAsState(
                    targetValue = if (isSelected) {
                        accentColor
                    } else {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "miuix-nav-tint",
                )
                LiquidBottomTab(
                    onClick = {
                        currentIndex = idx
                        if (reduceMotion) {
                            dampedDragAnimation.snapValue(idx.toFloat())
                        } else {
                            dampedDragAnimation.animateToValue(idx.toFloat())
                        }
                        currentOnSelect(destination)
                    },
                ) {
                    MiuixIcon(
                        imageVector = destination.icon(isSelected),
                        contentDescription = null,
                        tint = contentTint,
                        modifier = Modifier.size(22.dp),
                    )
                    MiuixText(
                        text = stringResource(destination.titleRes),
                        color = contentTint,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 第 2 层：隐藏放大着色层（纯展示、零点击拦截，供第 3 层液滴真实放大折射下方图标与文字）
        CompositionLocalProvider(LocalLiquidTabScale provides tabScaleProvider) {
            Row(
                modifier = Modifier
                    .clearAndSetSemantics {}
                    .alpha(0f)
                    .layerBackdrop(tabsBackdrop)
                    .graphicsLayer { translationX = panelOffset }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { Capsule() },
                        effects = {
                            val progress = if (reduceMotion) 0f else dampedDragAnimation.pressProgress
                            vibrancy()
                            blur(LiquidOptics.BAR_BLUR_DP.dp.toPx())
                            if (progress > 0f) {
                                val maxAllowed = (size.minDimension / 2f).coerceAtLeast(0f)
                                val h = (LiquidOptics.BAR_LENS_HEIGHT_DP.dp.toPx() * progress).coerceAtMost(maxAllowed)
                                val a = (LiquidOptics.BAR_LENS_AMOUNT_DP.dp.toPx() * progress).coerceAtMost(maxAllowed)
                                if (h > 0f && a > 0f) {
                                    lens(refractionHeight = h, refractionAmount = a)
                                }
                            }
                        },
                        highlight = {
                            Highlight.Default.copy(alpha = if (reduceMotion) 0f else dampedDragAnimation.pressProgress)
                        },
                        onDrawSurface = { drawRect(containerColor) },
                    )
                    .then(interactiveHighlight.modifier)
                    .height(FloatingNavBarDefaults.DropletHeight)
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .graphicsLayer(colorFilter = ColorFilter.tint(accentColor)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                destinations.forEachIndexed { idx, destination ->
                    val isSelected = idx == currentIndex
                    LiquidTabDisplay {
                        MiuixIcon(
                            imageVector = destination.icon(isSelected),
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(22.dp),
                        )
                        MiuixText(
                            text = stringResource(destination.titleRes),
                            color = accentColor,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // 第 3 层：联合采样 backdrop + tabsBackdrop 的滑移液态液滴（静止轻度折射，按压溢高膨胀）
        Box(
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .graphicsLayer {
                    translationX = if (isLtr) {
                        dampedDragAnimation.value * tabWidth + panelOffset
                    } else {
                        size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                    }
                }
                .then(interactiveHighlight.gestureModifier)
                .then(dampedDragAnimation.modifier)
                .drawBackdrop(
                    backdrop = combinedBackdrop,
                    shape = { Capsule() },
                    effects = {
                        val optics = LiquidOptics.computeDropletOptics(
                            pressProgress = dampedDragAnimation.pressProgress,
                            reduceMotion = reduceMotion,
                        )
                        if (optics.refractionHeightDp > 0f && optics.refractionAmountDp > 0f) {
                            val maxAllowed = (size.minDimension / 2f).coerceAtLeast(0f)
                            val h = optics.refractionHeightDp.dp.toPx().coerceAtMost(maxAllowed)
                            val a = optics.refractionAmountDp.dp.toPx().coerceAtMost(maxAllowed)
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
                    highlight = {
                        val optics = LiquidOptics.computeDropletOptics(
                            pressProgress = dampedDragAnimation.pressProgress,
                            reduceMotion = reduceMotion,
                        )
                        Highlight.Default.copy(alpha = optics.highlightAlpha)
                    },
                    shadow = {
                        val optics = LiquidOptics.computeDropletOptics(
                            pressProgress = dampedDragAnimation.pressProgress,
                            reduceMotion = reduceMotion,
                        )
                        Shadow(alpha = optics.shadowAlpha)
                    },
                    innerShadow = {
                        val optics = LiquidOptics.computeDropletOptics(
                            pressProgress = dampedDragAnimation.pressProgress,
                            reduceMotion = reduceMotion,
                        )
                        InnerShadow(
                            radius = optics.innerShadowRadiusDp.dp,
                            alpha = optics.innerShadowAlpha,
                        )
                    },
                    layerBlock = {
                        val (sx, sy) = LiquidOptics.computeVelocityScale(
                            baseScaleX = dampedDragAnimation.scaleX,
                            baseScaleY = dampedDragAnimation.scaleY,
                            velocity = dampedDragAnimation.velocity,
                            reduceMotion = reduceMotion,
                        )
                        scaleX = sx
                        scaleY = sy
                    },
                    onDrawSurface = {
                        val progress = dampedDragAnimation.pressProgress
                        drawRect(restTint, alpha = 1f - progress)
                        drawRect(pressedTint, alpha = progress)
                    },
                )
                .height(FloatingNavBarDefaults.DropletHeight)
                .fillMaxWidth(1f / count),
        )
    }
}

@Composable
private fun RowScope.LiquidTabDisplay(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val scale = LocalLiquidTabScale.current
    Column(
        modifier = modifier
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                val s = scale()
                scaleX = s
                scaleY = s
            },
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
private fun RowScope.LiquidBottomTab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val scale = LocalLiquidTabScale.current
    Column(
        modifier = modifier
            .clip(Capsule())
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                val s = scale()
                scaleX = s
                scaleY = s
            },
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/** 非液态玻璃模式或 API ≤ 32 回退：干净的原生 Miuix 胶囊底栏。 */
@Composable
private fun FallbackMiuixFloatingNavBar(
    destinations: List<ClockulaDestination>,
    selected: ClockulaDestination,
    onSelect: (ClockulaDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val barColor = miuixFloatingBarBackground()
    val shape = Capsule()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = FloatingNavBarDefaults.HorizontalMargin)
            .height(FloatingNavBarDefaults.BarHeight)
            .clip(shape)
            .background(barColor, shape)
            .border(
                width = 0.75.dp,
                color = MiuixTheme.colorScheme.outline.copy(alpha = 0.14f),
                shape = shape,
            )
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        destinations.forEach { destination ->
            val isSelected = destination == selected
            val contentTint by animateColorAsState(
                targetValue = if (isSelected) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                },
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "miuix-nav-fallback-tint",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(Capsule())
                    .background(
                        color = if (isSelected) {
                            MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        } else {
                            barColor.copy(alpha = 0f)
                        },
                        shape = Capsule(),
                    )
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(destination) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    MiuixIcon(
                        imageVector = destination.icon(isSelected),
                        contentDescription = null,
                        tint = contentTint,
                        modifier = Modifier.size(22.dp),
                    )
                    MiuixText(
                        text = stringResource(destination.titleRes),
                        color = contentTint,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
