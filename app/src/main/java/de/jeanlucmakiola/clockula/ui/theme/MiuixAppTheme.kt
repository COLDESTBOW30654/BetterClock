package de.jeanlucmakiola.clockula.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import de.jeanlucmakiola.floret.identity.FloretExpressiveTheme
import de.jeanlucmakiola.floret.prefs.Appearance
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/**
 * Miuix（HyperOS 规范）主题包装：
 * - 严格使用官方 `ThemeController` + `ColorSchemeMode` 配色规范：
 *   - 开启「动态取色」（且 API 31+）：`MonetDark` / `MonetLight`（跟随系统壁纸 Monet）；
 *   - 关闭「动态取色」或 API < 31：`Dark` / `Light`（Miuix 原生 HyperOS `#3482FF` / `#277AF7` 规范色板）。
 * - 「纯黑」模式（`ThemeMode.BLACK`）仅将 `background` / `surface` 置为纯黑，
 *   保留 Miuix 官方 `surfaceContainer` / `surfaceContainerHigh` / `surfaceContainerHighest` 层次令牌。
 * - 内层嵌套色彩桥接后的 `FloretExpressiveTheme`，使 `floret-kit` 组件与未迁移二级页严格沿用 Miuix 规范配色。
 */
@Composable
fun MiuixAppTheme(
    appearance: Appearance,
    darkTheme: Boolean,
    dynamicColor: Boolean,
    pureBlack: Boolean,
    content: @Composable () -> Unit,
) {
    val useMonet = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val schemeMode = when {
        useMonet && darkTheme -> ColorSchemeMode.MonetDark
        useMonet -> ColorSchemeMode.MonetLight
        darkTheme -> ColorSchemeMode.Dark
        else -> ColorSchemeMode.Light
    }
    val controller = remember(schemeMode, darkTheme) {
        ThemeController(
            colorSchemeMode = schemeMode,
            isDark = darkTheme,
        )
    }
    val baseColors = controller.currentColors()
    val resolvedColors = if (darkTheme && pureBlack) {
        baseColors.copy(
            background = Color.Black,
            surface = Color.Black,
        )
    } else {
        baseColors
    }
    val heroColors = buildSettingsHeroColors(
        colors = resolvedColors,
        darkTheme = darkTheme,
        pureBlack = pureBlack,
    )
    val bridgedScheme = resolvedColors.toMaterialColorScheme(darkTheme = darkTheme, pureBlack = pureBlack)
    val layoutFlags = appearance.layoutFlags()

    val effectiveController = remember(schemeMode, darkTheme, pureBlack, resolvedColors) {
        if (darkTheme && pureBlack) {
            ThemeController(
                colorSchemeMode = ColorSchemeMode.Dark,
                darkColors = resolvedColors,
                isDark = true,
            )
        } else {
            controller
        }
    }

    MiuixTheme(controller = effectiveController) {
        FloretExpressiveTheme(
            lightScheme = if (!darkTheme) bridgedScheme else ClockulaLightFallback,
            darkScheme = if (darkTheme) bridgedScheme else ClockulaDarkFallback,
            darkTheme = darkTheme,
            dynamicColor = false,
            pureBlack = pureBlack,
            typography = ClockulaTypography,
            compactLayout = layoutFlags.compactLayout,
            shapedActions = layoutFlags.shapedActions,
            reduceMotion = layoutFlags.reduceMotion,
        ) {
            CompositionLocalProvider(LocalSettingsHeroColors provides heroColors) {
                content()
            }
        }
    }
}

private const val TABULAR = "tnum"

/** 基于 `MiuixTheme.textStyles` 并启用等宽数字（`tnum`）的时钟读数样式（集中定义于 `ui/theme/`）。 */
@Composable
fun miuixDisplayReadoutStyle(): TextStyle = MiuixTheme.textStyles.title1.copy(
    fontSize = 44.sp,
    lineHeight = 50.sp,
    fontWeight = FontWeight.Light,
    fontFeatureSettings = TABULAR,
)

@Composable
fun miuixAlarmTimeStyle(): TextStyle = MiuixTheme.textStyles.title1.copy(
    fontSize = 36.sp,
    lineHeight = 42.sp,
    fontWeight = FontWeight.Light,
    fontFeatureSettings = TABULAR,
)

@Composable
fun miuixTimerReadoutStyle(): TextStyle = MiuixTheme.textStyles.title2.copy(
    fontSize = 32.sp,
    lineHeight = 38.sp,
    fontWeight = FontWeight.Normal,
    fontFeatureSettings = TABULAR,
)

@Composable
fun miuixStopwatchReadoutStyle(): TextStyle = MiuixTheme.textStyles.title1.copy(
    fontSize = 52.sp,
    lineHeight = 58.sp,
    fontWeight = FontWeight.Light,
    fontFeatureSettings = TABULAR,
)

@Composable
fun miuixTabularBodyStyle(): TextStyle = MiuixTheme.textStyles.body1.copy(
    fontFeatureSettings = TABULAR,
)

@Composable
fun miuixTabularSubtitleStyle(): TextStyle = MiuixTheme.textStyles.subtitle.copy(
    fontFeatureSettings = TABULAR,
)

private fun buildSettingsHeroColors(
    colors: Colors,
    darkTheme: Boolean,
    pureBlack: Boolean,
): SettingsHeroColors {
    val base = if (darkTheme && pureBlack) Color.Black else colors.background
    return if (darkTheme) {
        SettingsHeroColors(
            topGlow = lerp(base, colors.primary, 0.38f),
            midGlow = lerp(base, colors.primary, 0.14f),
            bottomFade = base,
        )
    } else {
        SettingsHeroColors(
            topGlow = lerp(base, colors.primary, 0.18f),
            midGlow = lerp(base, colors.primary, 0.07f),
            bottomFade = base,
        )
    }
}

private fun Colors.toMaterialColorScheme(darkTheme: Boolean, pureBlack: Boolean): ColorScheme {
    val baseBg = if (darkTheme && pureBlack) Color.Black else background
    val baseSurface = if (darkTheme && pureBlack) Color.Black else surface
    return if (darkTheme) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = primaryVariant,
            onTertiary = onPrimaryVariant,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            background = baseBg,
            onBackground = onBackground,
            surface = baseSurface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariantSummary,
            surfaceContainerLowest = if (pureBlack) Color.Black else baseBg,
            surfaceContainerLow = surfaceContainer,
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHighest,
            outline = outline,
            outlineVariant = dividerLine,
            error = error,
            onError = onError,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = primaryVariant,
            onTertiary = onPrimaryVariant,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            background = baseBg,
            onBackground = onBackground,
            surface = baseSurface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariantSummary,
            surfaceContainerLowest = baseBg,
            surfaceContainerLow = surfaceContainer,
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHighest,
            outline = outline,
            outlineVariant = dividerLine,
            error = error,
            onError = onError,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
        )
    }
}
