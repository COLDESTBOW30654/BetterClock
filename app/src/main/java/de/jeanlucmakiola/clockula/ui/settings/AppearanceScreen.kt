package de.jeanlucmakiola.clockula.ui.settings

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.data.appicon.LauncherIcon
import de.jeanlucmakiola.clockula.data.appicon.LauncherName
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.FullScreenPicker
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.LauncherNameChooser
import de.jeanlucmakiola.floret.components.OptionPicker
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.prefs.ThemeMode

/** How the app looks: the theme, wallpaper colours and the launcher icon and name. */
@Composable
internal fun AppearanceScreen(
    state: SettingsUiState.Loaded,
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    visible: Boolean,
) {
    val dynamicColorAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    var showTheme by rememberSaveable { mutableStateOf(false) }
    var showAppIcon by rememberSaveable { mutableStateOf(false) }
    var showAppName by rememberSaveable { mutableStateOf(false) }
    val launcherEntry by viewModel.launcherEntry.collectAsStateWithLifecycle()

    CollapsingScaffold(
        title = stringResource(R.string.settings_section_appearance),
        onBack = onBack,
        predictiveBack = true,
        visible = visible,
    ) {
        GroupedRow(
            title = stringResource(R.string.settings_theme),
            summary = themeModeLabel(state.appearance.themeMode),
            position = Position.Top,
            onClick = { showTheme = true },
        )
        GroupedRow(
            title = stringResource(R.string.settings_dynamic_color),
            summary = if (dynamicColorAvailable) {
                stringResource(R.string.settings_dynamic_color_hint)
            } else {
                stringResource(R.string.settings_dynamic_color_unavailable)
            },
            position = Position.Bottom,
            trailing = {
                Switch(
                    checked = state.appearance.dynamicColor && dynamicColorAvailable,
                    onCheckedChange = viewModel::onDynamicColorChanged,
                    enabled = dynamicColorAvailable,
                )
            },
            onClick = if (dynamicColorAvailable) {
                { viewModel.onDynamicColorChanged(!state.appearance.dynamicColor) }
            } else {
                null
            },
        )

        // A launcher concern rather than in-app styling, so its own group.
        Spacer(Modifier.height(16.dp))
        GroupedRow(
            title = stringResource(R.string.settings_app_icon),
            summary = launcherIconLabel(launcherEntry.icon),
            position = Position.Top,
            onClick = { showAppIcon = true },
        )
        GroupedRow(
            title = stringResource(R.string.settings_app_name),
            summary = launcherNameLabel(launcherEntry.name),
            position = Position.Bottom,
            onClick = { showAppName = true },
        )
    }

    if (showAppName) {
        // floret's side-by-side name cards, as Calendula and Agendula show
        // them; the mark is whichever icon is in effect.
        FullScreenPicker(
            title = stringResource(R.string.settings_app_name),
            onDismiss = { showAppName = false },
            predictiveBack = true,
        ) {
            LauncherNameChooser(
                summary = stringResource(R.string.settings_app_name_hint),
                options = LauncherName.entries.toList(),
                selected = launcherEntry.name,
                label = { launcherNameLabel(it) },
                onSelect = viewModel::onLauncherNameSelected,
                mark = { LauncherIconMark(launcherEntry.icon) },
            )
        }
    }

    if (showAppIcon) {
        // Both icons shown as previews; a tap applies at once and the picker
        // stays open so the choice stays visible (FullScreenPicker's third rung).
        FullScreenPicker(
            title = stringResource(R.string.settings_app_icon),
            onDismiss = { showAppIcon = false },
            predictiveBack = true,
        ) {
            Text(
                text = stringResource(R.string.settings_app_icon_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                LauncherIcon.entries.forEach { option ->
                    AppIconOptionCard(
                        icon = option,
                        selected = launcherEntry.icon == option,
                        onClick = { viewModel.onLauncherIconSelected(option) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    if (showTheme) {
        OptionPicker(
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

/** "Clock" follows the device's language; the brand is "Clockula" in all of them. */
@Composable
private fun launcherNameLabel(name: LauncherName): String = stringResource(
    when (name) {
        LauncherName.CLOCK -> R.string.app_name
        LauncherName.CLOCKULA -> R.string.app_brand_name
    },
)

/** One selectable launcher-icon preview: the icon over its name, framed as a card. */
@Composable
private fun AppIconOptionCard(
    icon: LauncherIcon,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) scheme.primaryContainer.copy(alpha = 0.4f) else scheme.surfaceContainerHigh)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) scheme.primary else scheme.outlineVariant,
                shape = shape,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 20.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LauncherIconMark(icon)
        Text(
            text = launcherIconLabel(icon),
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .then(
                    if (selected) {
                        Modifier.background(scheme.primary)
                    } else {
                        Modifier.border(1.dp, scheme.outlineVariant, CircleShape)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/** The adaptive icon rebuilt as a squircle, the way AppLogo draws it. */
@Composable
private fun LauncherIconMark(icon: LauncherIcon) {
    Box(
        modifier = Modifier
            .size(ICON_PREVIEW_SIZE)
            .clip(RoundedCornerShape(18.dp))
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
            modifier = Modifier.requiredSize(ICON_PREVIEW_SIZE * ICON_PREVIEW_OVERSCAN),
        )
    }
}

private val ICON_PREVIEW_SIZE = 64.dp

/** As AppLogo's overscan: the foreground's safe margin would leave the mark small at 1:1. */
private const val ICON_PREVIEW_OVERSCAN = 1.5f
