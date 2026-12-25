package de.jeanlucmakiola.clockula.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.sign

/**
 * 上游 `Kyant0/AndroidLiquidGlass` (`kmp` 分支) 光学参数与纯 JVM 数值助手：
 * 将静止态轻度透镜与按压/拖动全强度溢高液滴无缝插值，便于单元测试覆盖边界。
 */
internal data class DropletOptics(
    val refractionHeightDp: Float,
    val refractionAmountDp: Float,
    val highlightAlpha: Float,
    val shadowAlpha: Float,
    val innerShadowRadiusDp: Float,
    val innerShadowAlpha: Float,
)

internal object LiquidOptics {
    const val PRESSED_DROPLET_SCALE: Float = 78f / 56f
    const val BASE_BAR_HEIGHT_DP: Float = 64f
    const val DROPLET_HEIGHT_DP: Float = 56f
    const val BAR_BLUR_DP: Float = 8f
    const val BAR_LENS_HEIGHT_DP: Float = 24f
    const val BAR_LENS_AMOUNT_DP: Float = 24f
    const val BUTTON_BLUR_DP: Float = 2f
    const val BUTTON_LENS_HEIGHT_DP: Float = 12f
    const val BUTTON_LENS_AMOUNT_DP: Float = 24f
    const val MAX_PANEL_SHIFT_DP: Float = 4f
    const val TAB_PRESS_SCALE: Float = 1.2f

    /**
     * 计算液滴指示胶囊在 [pressProgress]（0..1）下的光学插值参数：
     * - 静止态保留轻度折射与高光轮廓（不按压也能看出液态质感）；
     * - 按压/拖动时无缝放大至上游 `LiquidBottomTabs.kt` 全强度参数。
     */
    fun computeDropletOptics(pressProgress: Float, reduceMotion: Boolean): DropletOptics {
        if (reduceMotion) {
            return DropletOptics(
                refractionHeightDp = 0f,
                refractionAmountDp = 0f,
                highlightAlpha = 0.35f,
                shadowAlpha = 0.14f,
                innerShadowRadiusDp = 0f,
                innerShadowAlpha = 0f,
            )
        }
        val p = pressProgress.coerceIn(0f, 1f)
        return DropletOptics(
            refractionHeightDp = lerp(6f, 10f, p),
            refractionAmountDp = lerp(10f, 14f, p),
            highlightAlpha = lerp(0.45f, 1f, p),
            shadowAlpha = lerp(0.18f, 1f, p),
            innerShadowRadiusDp = lerp(4f, 8f, p),
            innerShadowAlpha = lerp(0.35f, 1f, p),
        )
    }

    /** 速度驱动的液滴果冻拉伸/压缩比例 `(scaleX, scaleY)`。 */
    fun computeVelocityScale(baseScaleX: Float, baseScaleY: Float, velocity: Float, reduceMotion: Boolean): Pair<Float, Float> {
        if (reduceMotion) return 1f to 1f
        val v = velocity / 10f
        val sx = baseScaleX / (1f - (v * 0.75f).coerceIn(-0.2f, 0.2f))
        val sy = baseScaleY * (1f - (v * 0.25f).coerceIn(-0.2f, 0.2f))
        return sx to sy
    }

    /** 边缘过度拖拽时的整条底栏阻尼偏移（`EaseOut` 曲线）。 */
    fun computePanelOffsetPx(
        dragOffsetPx: Float,
        maxWidthPx: Float,
        maxShiftPx: Float,
        reduceMotion: Boolean,
    ): Float {
        if (reduceMotion || maxWidthPx <= 0f) return 0f
        val fraction = (dragOffsetPx / maxWidthPx).coerceIn(-1f, 1f)
        val a = abs(fraction)
        // Cubic EaseOut 近似：1 - (1 - x)^3，保持纯 JVM 零 Compose 依赖。
        val eased = 1f - (1f - a) * (1f - a) * (1f - a)
        return maxShiftPx * fraction.sign * eased
    }
}

/** 连续曲率胶囊形状（来自 `io.github.kyant0:shapes`）。 */
fun liquidCapsuleShape(): Shape = Capsule()

/** 液态玻璃底栏主容器半透明底色（对齐 `Kyant0/AndroidLiquidGlass` `LiquidBottomTabs.kt`）。 */
@Composable
fun liquidBarContainerColor(isDark: Boolean): Color =
    if (isDark) Color(0xFF121212).copy(alpha = 0.40f) else Color(0xFFFAFAFA).copy(alpha = 0.40f)

/** 液态玻璃选中液滴静止态柔和底色（对齐上游 10% 黑/白）。 */
@Composable
fun liquidDropletRestTint(isDark: Boolean): Color =
    if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.10f)

/** 液态玻璃选中液滴按压态微暗压痕底色（对齐上游 3% 黑）。 */
@Composable
fun liquidDropletPressedTint(): Color = Color.Black.copy(alpha = 0.03f)

/** 交互式 AGSL 径向高光着色（集中管理颜色字面量于 `ui/theme/`）。 */
fun liquidHighlightGlowColor(alpha: Float): Color = Color.White.copy(alpha = alpha.coerceIn(0f, 1f))

/** 液体按钮（FAB / 到期态 `LivePill`）`BlendMode.Hue` 之后的半透明着色叠层。 */
fun liquidButtonHueOverlayColor(tint: Color): Color = tint.copy(alpha = 0.75f)

/** 液体按钮静态轻度边框高光色。 */
fun liquidRimBorderColor(isDark: Boolean): Color =
    Color.White.copy(alpha = if (isDark) 0.30f else 0.58f)

/**
 * 通用液态玻璃作用层预设（供顶栏、弹层等常规容器使用）。
 */
enum class GlassRole(
    val blurRadius: Dp,
    val lensHeight: Dp,
    val lensAmount: Dp,
    val tintAlpha: Float,
    val depthEffect: Boolean = false,
    val chromaticAberration: Boolean = false,
    val elevated: Boolean = false,
) {
    NAV_BAR(
        blurRadius = 8.dp,
        lensHeight = 24.dp,
        lensAmount = 24.dp,
        tintAlpha = 0.40f,
        depthEffect = true,
        chromaticAberration = true,
        elevated = true,
    ),
    LENS_PILL(
        blurRadius = 1.5.dp,
        lensHeight = 10.dp,
        lensAmount = 14.dp,
        tintAlpha = 0.10f,
        depthEffect = true,
        chromaticAberration = true,
        elevated = false,
    ),
    FLOATING_PILL(
        blurRadius = 2.dp,
        lensHeight = 12.dp,
        lensAmount = 24.dp,
        tintAlpha = 0.24f,
        depthEffect = true,
        chromaticAberration = true,
        elevated = true,
    ),
    TOP_BAR(
        blurRadius = 10.dp,
        lensHeight = 0.dp,
        lensAmount = 0.dp,
        tintAlpha = 0.52f,
    ),
    FAB(
        blurRadius = 2.dp,
        lensHeight = 12.dp,
        lensAmount = 24.dp,
        tintAlpha = 0.75f,
        depthEffect = true,
        chromaticAberration = true,
        elevated = true,
    ),
    POPUP(
        blurRadius = 12.dp,
        lensHeight = 10.dp,
        lensAmount = 14.dp,
        tintAlpha = 0.58f,
        depthEffect = true,
        elevated = true,
    ),
    DIALOG(
        blurRadius = 16.dp,
        lensHeight = 12.dp,
        lensAmount = 16.dp,
        tintAlpha = 0.65f,
        depthEffect = true,
        elevated = true,
    ),
}

/**
 * 可复用的液态玻璃背景修饰符（供通用浮层与顶栏使用）：
 * - [backdrop] 必须由**兄弟内容层**通过 `rememberLayerBackdrop()` + `.layerBackdrop(...)` 提供，
 *   绝不能是包含当前组件本身的祖先层。
 */
@Composable
fun Modifier.liquidGlassSurface(
    shape: Shape,
    role: GlassRole,
    enabled: Boolean = LocalLiquidGlass.current,
    reduceMotion: Boolean = false,
    backdrop: LayerBackdrop? = LocalAppBackdrop.current,
    baseColor: Color = MiuixTheme.colorScheme.surfaceContainerHigh,
    borderColor: Color = MiuixTheme.colorScheme.outline.copy(alpha = 0.22f),
    isDark: Boolean = baseColor.luminance() < 0.4f,
): Modifier {
    if (enabled && backdrop != null && isLiquidGlassSupported()) {
        val tint = baseColor.copy(alpha = role.tintAlpha)
        val sheenTop = Color.White.copy(alpha = if (isDark) 0.16f else 0.36f)
        val sheenBottom = Color.White.copy(alpha = if (isDark) 0.02f else 0.06f)
        val rimHighlight = Color.White.copy(alpha = if (isDark) 0.32f else 0.62f)
        val rimBottom = if (isDark) Color.White.copy(alpha = 0.08f) else borderColor.copy(alpha = 0.26f)
        val supportsLens = !reduceMotion &&
            (shape is CornerBasedShape || shape is Capsule) &&
            role.lensHeight > 0.dp &&
            role.lensAmount > 0.dp
        val shadow = if (role.elevated) {
            Shadow(
                radius = 18.dp,
                offset = DpOffset(0.dp, 6.dp),
                color = Color.Black,
                alpha = if (isDark) 0.38f else 0.14f,
            )
        } else {
            Shadow.Default
        }
        val innerShadow = if (role.depthEffect && !reduceMotion) {
            InnerShadow(
                radius = 8.dp,
                offset = DpOffset(0.dp, 1.dp),
                color = Color.White,
                alpha = if (isDark) 0.12f else 0.28f,
            )
        } else {
            InnerShadow.Default
        }
        return this
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    val blurPx = role.blurRadius.toPx()
                    if (blurPx > 0f) blur(blurPx)
                    if (supportsLens) {
                        val maxAllowed = (size.minDimension / 2f).coerceAtLeast(0f)
                        val heightPx = role.lensHeight.toPx().coerceAtMost(maxAllowed)
                        val amountPx = role.lensAmount.toPx().coerceAtMost(maxAllowed)
                        if (heightPx > 0f && amountPx > 0f) {
                            lens(
                                refractionHeight = heightPx,
                                refractionAmount = amountPx,
                                depthEffect = role.depthEffect,
                                chromaticAberration = role.chromaticAberration,
                            )
                        }
                    }
                },
                highlight = { Highlight.Default },
                shadow = { shadow },
                innerShadow = { innerShadow },
                onDrawSurface = {
                    drawRect(tint)
                    drawRect(Brush.verticalGradient(listOf(sheenTop, Color.Transparent, sheenBottom)))
                },
            )
            .border(
                width = 0.85.dp,
                brush = Brush.verticalGradient(listOf(rimHighlight, borderColor.copy(alpha = 0.14f), rimBottom)),
                shape = shape,
            )
    }
    return this
        .clip(shape)
        .background(baseColor, shape)
        .border(width = 0.75.dp, color = borderColor.copy(alpha = 0.14f), shape = shape)
}

/** 悬浮底栏回退底色：严格使用 Miuix 官方 `surfaceContainerHigh` 令牌。 */
@Composable
fun miuixFloatingBarBackground(): Color = MiuixTheme.colorScheme.surfaceContainerHigh

/** 液态玻璃非启用时的选中底色（Miuix 令牌）。 */
@Composable
fun liquidLensBorderColor(isDark: Boolean): Color =
    Color.White.copy(alpha = if (isDark) 0.44f else 0.78f)

/** 液态玻璃选中透镜表面底色。 */
@Composable
fun liquidLensFillColor(isDark: Boolean): Color =
    Color.White.copy(alpha = if (isDark) 0.14f else 0.36f)
