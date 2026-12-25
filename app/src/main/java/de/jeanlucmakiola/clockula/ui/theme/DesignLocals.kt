package de.jeanlucmakiola.clockula.ui.theme

import android.os.Build
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.kyant.backdrop.backdrops.LayerBackdrop
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle

/** 当前生效的设计体系（默认 Miuix，可热切换至 MD3）。 */
val LocalDesignStyle: ProvidableCompositionLocal<DesignStyle> =
    staticCompositionLocalOf { DesignStyle.MIUIX }

/** 经过 API 33+ 与 Miuix 条件综合计算后的液态玻璃实际生效状态。 */
val LocalLiquidGlass: ProvidableCompositionLocal<Boolean> =
    staticCompositionLocalOf { false }

/** 由主壳层内容区提供的共享采样层（严禁将前景玻璃元素包入此层，避免自采样闪屏）。 */
val LocalAppBackdrop: ProvidableCompositionLocal<LayerBackdrop?> =
    compositionLocalOf { null }

/** Miuix 设置页顶部渐变光晕色板（所有颜色字面量仅允许在 `ui/theme/` 内定义）。 */
data class SettingsHeroColors(
    val topGlow: Color,
    val midGlow: Color,
    val bottomFade: Color,
)

val LocalSettingsHeroColors: ProvidableCompositionLocal<SettingsHeroColors> =
    staticCompositionLocalOf {
        SettingsHeroColors(
            topGlow = Color(0xFF1A237E),
            midGlow = Color(0xFF0B1038),
            bottomFade = Color.Black,
        )
    }

/** 液态玻璃折射依赖 Android 13（API 33）的 AGSL RuntimeShader。 */
fun isLiquidGlassSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
    sdkInt >= Build.VERSION_CODES.TIRAMISU

/** 综合设计风格、用户开关与系统版本计算实际是否启用液态玻璃。 */
fun resolveLiquidGlass(
    style: DesignStyle,
    enabled: Boolean,
    sdkInt: Int = Build.VERSION.SDK_INT,
): Boolean = style == DesignStyle.MIUIX && enabled && isLiquidGlassSupported(sdkInt)
