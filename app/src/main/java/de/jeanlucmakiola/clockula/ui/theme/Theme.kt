package de.jeanlucmakiola.clockula.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.floret.identity.FloretExpressiveTheme
import de.jeanlucmakiola.floret.identity.reduced
import de.jeanlucmakiola.floret.identity.rememberReduceMotion
import de.jeanlucmakiola.floret.prefs.ActionStyle
import de.jeanlucmakiola.floret.prefs.Appearance
import de.jeanlucmakiola.floret.prefs.LayoutDensity
import de.jeanlucmakiola.floret.prefs.isPureBlack

/**
 * 统一主题入口：按 [designStyle] 在 Miuix（默认）与 MD3（Material 3 Expressive）之间热切换，
 * 并向下提供 [LocalDesignStyle] 与经过版本门槛计算后的 [LocalLiquidGlass]。
 */
@Composable
fun AppTheme(
    appearance: Appearance,
    darkTheme: Boolean,
    designStyle: DesignStyle,
    liquidGlass: Boolean,
    dynamicColor: Boolean = appearance.dynamicColor,
    pureBlack: Boolean = darkTheme && appearance.themeMode.isPureBlack,
    content: @Composable () -> Unit,
) {
    val effectiveLiquidGlass = resolveLiquidGlass(style = designStyle, enabled = liquidGlass)
    val blockColors = if (darkTheme) DarkRepeatBlockColors else LightRepeatBlockColors
    CompositionLocalProvider(
        LocalDesignStyle provides designStyle,
        LocalLiquidGlass provides effectiveLiquidGlass,
        LocalRepeatBlockColors provides blockColors,
    ) {
        when (designStyle) {
            DesignStyle.MIUIX -> MiuixAppTheme(
                appearance = appearance,
                darkTheme = darkTheme,
                dynamicColor = dynamicColor,
                pureBlack = pureBlack,
                content = content,
            )
            DesignStyle.MD3 -> ClockulaTheme(
                appearance = appearance,
                darkTheme = darkTheme,
                dynamicColor = dynamicColor,
                pureBlack = pureBlack,
                content = content,
            )
        }
    }
}

/**
 * MD3（Material 3 Expressive）主题入口：
 * - 动态取色（API 31+）与浅色/深色/纯黑回退均通过 `FloretExpressiveTheme` 处理；
 * - 显式覆盖为官方 `MotionScheme.expressive()`（在开启「减弱动态效果」或系统移除动画时
 *   经 `reduced()` 保持位移动画立即到位、保留淡入淡出）并注入 [ClockulaShapes]；
 * - 不修改 `floret-kit` 子模块，也不影响 Miuix 分支。
 */
@Composable
fun ClockulaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    pureBlack: Boolean = false,
    compactLayout: Boolean = false,
    shapedActions: Boolean = false,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    FloretExpressiveTheme(
        lightScheme = ClockulaLightFallback,
        darkScheme = ClockulaDarkFallback,
        darkTheme = darkTheme,
        dynamicColor = dynamicColor,
        pureBlack = pureBlack,
        typography = ClockulaTypography,
        compactLayout = compactLayout,
        shapedActions = shapedActions,
        reduceMotion = reduceMotion,
    ) {
        val motionReduced = rememberReduceMotion()
        val motionScheme = remember(motionReduced) {
            val base = MotionScheme.expressive()
            if (motionReduced) base.reduced() else base
        }
        MaterialTheme(
            colorScheme = MaterialTheme.colorScheme,
            typography = MaterialTheme.typography,
            shapes = ClockulaShapes,
            motionScheme = motionScheme,
            content = content,
        )
    }
}

/** [ClockulaTheme] with the stored [appearance]'s density, buttons and motion choices. */
@Composable
fun ClockulaTheme(
    appearance: Appearance,
    darkTheme: Boolean,
    dynamicColor: Boolean = appearance.dynamicColor,
    pureBlack: Boolean = darkTheme && appearance.themeMode.isPureBlack,
    content: @Composable () -> Unit,
) = ClockulaTheme(
    darkTheme = darkTheme,
    dynamicColor = dynamicColor,
    pureBlack = pureBlack,
    compactLayout = appearance.layoutFlags().compactLayout,
    shapedActions = appearance.layoutFlags().shapedActions,
    reduceMotion = appearance.layoutFlags().reduceMotion,
    content = content,
)

/** What [ClockulaTheme] hands floret's theme for the shared Density, Buttons and Reduce motion choices. */
internal data class LayoutFlags(val compactLayout: Boolean, val shapedActions: Boolean, val reduceMotion: Boolean)

internal fun Appearance.layoutFlags(): LayoutFlags = LayoutFlags(
    compactLayout = density == LayoutDensity.COMPACT,
    shapedActions = actionStyle == ActionStyle.SHAPES,
    reduceMotion = reduceMotion,
)
