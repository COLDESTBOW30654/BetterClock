package de.jeanlucmakiola.clockula.ui.settings

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.data.appicon.LauncherIcon
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.ActionShapes
import de.jeanlucmakiola.clockula.ui.common.AdaptiveChoiceRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveFullScreenPicker
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveHint
import de.jeanlucmakiola.clockula.ui.common.AdaptiveOptionPicker
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRadioRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSectionHeader
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSubScaffold
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSwitchRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.isLiquidGlassSupported
import de.jeanlucmakiola.floret.components.ActionStylePreview
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.components.PreviewOptionRow
import de.jeanlucmakiola.floret.prefs.ActionStyle
import de.jeanlucmakiola.floret.prefs.LayoutDensity
import de.jeanlucmakiola.floret.prefs.ThemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 外观设置页：双设计体系、液态玻璃、深浅色、动态取色、布局密度、动态效果与启动器图标。 */
@Composable
internal fun AppearanceScreen(
    state: SettingsUiState.Loaded,
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    visible: Boolean,
) {
    val dynamicColorAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val liquidGlassSupported = isLiquidGlassSupported()
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    var showTheme by rememberSaveable { mutableStateOf(false) }
    var showAppIcon by rememberSaveable { mutableStateOf(false) }
    val launcherEntry by viewModel.launcherEntry.collectAsStateWithLifecycle()

    AdaptiveSubScaffold(
        title = stringResource(R.string.settings_section_appearance),
        onBack = onBack,
        predictiveBack = true,
        visible = visible,
    ) {
        AdaptiveSectionHeader(stringResource(R.string.settings_design_style))
        AdaptiveChoiceRow(
            options = DesignStyle.entries,
            selected = state.designStyle,
            label = { designStyleLabel(it) },
            onSelect = viewModel::onDesignStyleSelected,
        )
        AdaptiveHint(text = stringResource(R.string.settings_design_style_hint))

        if (state.designStyle == DesignStyle.MIUIX) {
            Spacer(Modifier.height(8.dp))
            val glassSummary = when {
                !liquidGlassSupported -> stringResource(R.string.settings_liquid_glass_unavailable)
                state.appearance.reduceMotion -> stringResource(R.string.settings_liquid_glass_reduced_motion_hint)
                else -> stringResource(R.string.settings_liquid_glass_hint)
            }
            AdaptiveGroupCard {
                AdaptiveSwitchRow(
                    title = stringResource(R.string.settings_liquid_glass),
                    summary = glassSummary,
                    checked = state.liquidGlass && liquidGlassSupported,
                    onCheckedChange = viewModel::onLiquidGlassChanged,
                    enabled = liquidGlassSupported,
                    position = Position.Alone,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        AdaptiveGroupCard {
            AdaptiveRow(
                title = stringResource(R.string.settings_theme),
                summary = themeModeLabel(state.appearance.themeMode),
                position = Position.Top,
                showArrow = true,
                onClick = { showTheme = true },
            )
            val activeDynamicColor = if (isMiuix) state.miuixDynamicColor else state.appearance.dynamicColor
            AdaptiveSwitchRow(
                title = stringResource(R.string.settings_dynamic_color),
                summary = if (dynamicColorAvailable) {
                    stringResource(R.string.settings_dynamic_color_hint)
                } else {
                    stringResource(R.string.settings_dynamic_color_unavailable)
                },
                checked = activeDynamicColor && dynamicColorAvailable,
                onCheckedChange = { enabled ->
                    if (isMiuix) viewModel.onMiuixDynamicColorChanged(enabled)
                    else viewModel.onDynamicColorChanged(enabled)
                },
                enabled = dynamicColorAvailable,
                position = Position.Bottom,
            )
        }

        Spacer(Modifier.height(8.dp))
        AdaptiveSectionHeader(stringResource(R.string.settings_density))
        AdaptiveChoiceRow(
            options = LayoutDensity.entries,
            selected = state.appearance.density,
            label = { densityLabel(it) },
            onSelect = viewModel::onDensitySelected,
        )
        AdaptiveHint(text = stringResource(R.string.settings_density_hint))

        if (!isMiuix) {
            Spacer(Modifier.height(8.dp))
            AdaptiveSectionHeader(stringResource(R.string.settings_buttons))
            PreviewOptionRow(
                options = ActionStyle.entries,
                selected = state.appearance.actionStyle,
                label = { actionStyleLabel(it) },
                onSelect = viewModel::onActionStyleSelected,
                preview = { ActionStylePreview(ActionShapes.Preview, shaped = it == ActionStyle.SHAPES) },
            )
        }

        Spacer(Modifier.height(8.dp))
        AdaptiveSectionHeader(stringResource(R.string.settings_motion))
        AdaptiveGroupCard {
            AdaptiveSwitchRow(
                title = stringResource(R.string.settings_reduce_motion),
                summary = stringResource(R.string.settings_reduce_motion_hint),
                checked = state.appearance.reduceMotion,
                onCheckedChange = viewModel::onReduceMotionChanged,
                position = Position.Alone,
            )
        }

        Spacer(Modifier.height(16.dp))
        AdaptiveGroupCard {
            AdaptiveRow(
                title = stringResource(R.string.settings_app_icon),
                summary = launcherIconLabel(launcherEntry.icon),
                position = Position.Alone,
                showArrow = true,
                onClick = { showAppIcon = true },
            )
        }
    }

    if (showAppIcon) {
        AdaptiveFullScreenPicker(
            title = stringResource(R.string.settings_app_icon),
            onDismiss = { showAppIcon = false },
            predictiveBack = true,
        ) {
            AdaptiveText(
                text = stringResource(R.string.settings_app_icon_hint),
                style = if (isMiuix) MiuixTheme.textStyles.body2 else MaterialTheme.typography.bodyMedium,
                color = if (isMiuix) {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(16.dp))
            if (isMiuix) {
                AdaptiveGroupCard {
                    LauncherIcon.entries.forEach { iconOption ->
                        AdaptiveRadioRow(
                            title = launcherIconLabel(iconOption),
                            selected = launcherEntry.icon == iconOption,
                            leading = {
                                Box(modifier = Modifier.padding(end = 12.dp)) {
                                    LauncherIconMark(iconOption, size = 44.dp)
                                }
                            },
                            onClick = { viewModel.onLauncherIconSelected(iconOption) },
                        )
                    }
                }
            } else {
                PreviewOptionRow(
                    options = LauncherIcon.entries.toList(),
                    selected = launcherEntry.icon,
                    label = { launcherIconLabel(it) },
                    onSelect = viewModel::onLauncherIconSelected,
                    preview = { LauncherIconMark(it) },
                    spacing = 16.dp,
                )
            }
        }
    }

    if (showTheme) {
        AdaptiveOptionPicker(
            title = stringResource(R.string.settings_theme),
            options = ThemeMode.entries.toList(),
            selected = state.appearance.themeMode,
            label = { themeModeLabel(it) },
            summary = { mode ->
                if (mode == ThemeMode.BLACK) stringResource(R.string.settings_theme_black_summary) else null
            },
            onSelect = viewModel::onThemeModeSelected,
            onDismiss = { showTheme = false },
        )
    }
}

@Composable
private fun designStyleLabel(style: DesignStyle): String = stringResource(
    when (style) {
        DesignStyle.MIUIX -> R.string.settings_design_style_miuix
        DesignStyle.MD3 -> R.string.settings_design_style_md3
    },
)

@Composable
private fun themeModeLabel(mode: ThemeMode): String = stringResource(
    when (mode) {
        ThemeMode.SYSTEM -> R.string.settings_theme_system
        ThemeMode.LIGHT -> R.string.settings_theme_light
        ThemeMode.DARK -> R.string.settings_theme_dark
        ThemeMode.BLACK -> R.string.settings_theme_black
    },
)

@Composable
private fun launcherIconLabel(icon: LauncherIcon): String = stringResource(
    when (icon) {
        LauncherIcon.BLOOM -> R.string.settings_app_icon_bloom
        LauncherIcon.PLAIN -> R.string.settings_app_icon_plain
    },
)

@Composable
private fun densityLabel(density: LayoutDensity): String = stringResource(
    when (density) {
        LayoutDensity.COMFORTABLE -> R.string.settings_density_comfortable
        LayoutDensity.COMPACT -> R.string.settings_density_compact
    },
)

@Composable
private fun actionStyleLabel(style: ActionStyle): String = stringResource(
    when (style) {
        ActionStyle.ICONS -> R.string.settings_buttons_icons
        ActionStyle.SHAPES -> R.string.settings_buttons_shapes
    },
)

@Composable
private fun LauncherIconMark(
    icon: LauncherIcon,
    size: androidx.compose.ui.unit.Dp = ICON_PREVIEW_SIZE,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(colorResource(R.color.ic_launcher_background)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(
                when (icon) {
                    LauncherIcon.BLOOM -> R.drawable.ic_launcher_foreground
                    LauncherIcon.PLAIN -> R.drawable.ic_launcher_foreground_plain
                },
            ),
            contentDescription = null,
            modifier = Modifier.requiredSize(size * ICON_PREVIEW_OVERSCAN),
        )
    }
}

private val ICON_PREVIEW_SIZE = 64.dp
private const val ICON_PREVIEW_OVERSCAN = 1.5f
