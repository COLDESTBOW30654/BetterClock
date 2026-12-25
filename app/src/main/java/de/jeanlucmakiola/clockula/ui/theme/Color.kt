package de.jeanlucmakiola.clockula.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * 鼠尾草绿种子色（Hue 约 90 度），用于推导关闭动态取色或 API < 31 时的完整 MD3 静态回退色板。
 */
val ClockulaSeed: Color = Color(0xFF6B7A5C)

/**
 * 完整 M3 浅色回退色板（覆盖全部 36 个语义角色，避免缺失项落回 Material 默认紫色 `#6750A4`）。
 * 全部前景/背景组合均已校验达到 WCAG AA/AAA 对比度要求。
 */
val ClockulaLightFallback = lightColorScheme(
    primary = Color(0xFF4E6629),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCFEFA0),
    onPrimaryContainer = Color(0xFF131F00),
    secondary = Color(0xFF596248),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDDE6C6),
    onSecondaryContainer = Color(0xFF161E0A),
    tertiary = Color(0xFF386663),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFBBECE8),
    onTertiaryContainer = Color(0xFF00201E),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF9FAEF),
    onBackground = Color(0xFF1A1C16),
    surface = Color(0xFFF9FAEF),
    onSurface = Color(0xFF1A1C16),
    surfaceVariant = Color(0xFFE1E4D5),
    onSurfaceVariant = Color(0xFF44483D),
    surfaceDim = Color(0xFFDADBD0),
    surfaceBright = Color(0xFFF9FAEF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F4E9),
    surfaceContainer = Color(0xFFEEEFE3),
    surfaceContainerHigh = Color(0xFFE8E9DE),
    surfaceContainerHighest = Color(0xFFE2E3D8),
    outline = Color(0xFF75796C),
    outlineVariant = Color(0xFFC5C8BA),
    inverseSurface = Color(0xFF2F312A),
    inverseOnSurface = Color(0xFFF1F2E6),
    inversePrimary = Color(0xFFB4D286),
    scrim = Color(0xFF000000),
)

/**
 * 完整 M3 深色回退色板（覆盖全部 36 个语义角色，AMOLED 纯黑模式仍通过 `toPureBlack()` 处理）。
 */
val ClockulaDarkFallback = darkColorScheme(
    primary = Color(0xFFB4D286),
    onPrimary = Color(0xFF223600),
    primaryContainer = Color(0xFF374E12),
    onPrimaryContainer = Color(0xFFCFEFA0),
    secondary = Color(0xFFC1CBAB),
    onSecondary = Color(0xFF2B331D),
    secondaryContainer = Color(0xFF414A32),
    onSecondaryContainer = Color(0xFFDDE6C6),
    tertiary = Color(0xFFA0D0CC),
    onTertiary = Color(0xFF003734),
    tertiaryContainer = Color(0xFF1F4E4B),
    onTertiaryContainer = Color(0xFFBBECE8),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF12140E),
    onBackground = Color(0xFFE2E3D8),
    surface = Color(0xFF12140E),
    onSurface = Color(0xFFE2E3D8),
    surfaceVariant = Color(0xFF44483D),
    onSurfaceVariant = Color(0xFFC5C8BA),
    surfaceDim = Color(0xFF12140E),
    surfaceBright = Color(0xFF383A32),
    surfaceContainerLowest = Color(0xFF0D0F09),
    surfaceContainerLow = Color(0xFF1A1C16),
    surfaceContainer = Color(0xFF1E201A),
    surfaceContainerHigh = Color(0xFF282B24),
    surfaceContainerHighest = Color(0xFF33362E),
    outline = Color(0xFF8F9285),
    outlineVariant = Color(0xFF44483D),
    inverseSurface = Color(0xFFE2E3D8),
    inverseOnSurface = Color(0xFF2F312A),
    inversePrimary = Color(0xFF4E6629),
    scrim = Color(0xFF000000),
)
