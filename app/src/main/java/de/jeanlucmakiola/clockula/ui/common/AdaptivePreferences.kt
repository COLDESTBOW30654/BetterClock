package de.jeanlucmakiola.clockula.ui.common

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.components.GroupedHint
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.GroupedSectionHeader
import de.jeanlucmakiola.floret.components.GroupedSurface
import de.jeanlucmakiola.floret.components.GroupedSwitchRow
import de.jeanlucmakiola.floret.components.Position
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle as MiuixSmallTitle
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val MiuixHorizontalInset: Dp = 12.dp

/** 分组小标题：Miuix 下使用 `SmallTitle`，MD3 下沿用 `GroupedSectionHeader`。 */
@Composable
internal fun AdaptiveSectionHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixSmallTitle(
            text = text,
            modifier = modifier.padding(top = 8.dp),
            textColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    } else {
        GroupedSectionHeader(text = text, modifier = modifier)
    }
}

/** 分组说明文字：Miuix 下使用 `footnote1`，MD3 下沿用 `GroupedHint`。 */
@Composable
internal fun AdaptiveHint(
    text: String,
    modifier: Modifier = Modifier,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixText(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 6.dp),
        )
    } else {
        GroupedHint(text = text, modifier = modifier)
    }
}

/** 圆角分组容器：Miuix 下包裹单个 `Card`（合并内部行），MD3 下直通内容由 `GroupedRow` 自绘圆角。 */
@Composable
internal fun AdaptiveGroupCard(
    modifier: Modifier = Modifier,
    insideMargin: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixCard(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = MiuixHorizontalInset),
            cornerRadius = MiuixCardDefaults.CornerRadius,
            insideMargin = insideMargin,
            content = content,
        )
    } else {
        androidx.compose.foundation.layout.Column(modifier = modifier, content = content)
    }
}

/** 通用设置/列表行：Miuix 下使用 `BasicComponent` 或 `ArrowPreference`。 */
@Composable
internal fun AdaptiveRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    position: Position = Position.Alone,
    enabled: Boolean = true,
    dimmed: Boolean = false,
    showArrow: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        val alphaMod = if (dimmed) modifier.alpha(0.5f) else modifier
        if (showArrow && onClick != null) {
            ArrowPreference(
                title = title,
                summary = summary,
                startAction = leading,
                endActions = trailing ?: {},
                onClick = onClick,
                enabled = enabled && !dimmed,
                modifier = alphaMod,
            )
        } else {
            BasicComponent(
                title = title,
                summary = summary,
                startAction = leading,
                endActions = trailing ?: {},
                onClick = if (enabled && !dimmed) onClick else null,
                enabled = enabled && !dimmed,
                modifier = alphaMod,
            )
        }
    } else {
        GroupedRow(
            title = title,
            summary = summary,
            position = position,
            dimmed = dimmed,
            modifier = modifier,
            leading = leading,
            trailing = if (trailing != null) {
                { androidx.compose.foundation.layout.Row { trailing() } }
            } else {
                null
            },
            onClick = if (enabled) onClick else null,
        )
    }
}

/** 带开关的偏好行：Miuix 下使用 `SwitchPreference`，MD3 下沿用 `GroupedSwitchRow`。 */
@Composable
internal fun AdaptiveSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    position: Position = Position.Alone,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        SwitchPreference(
            title = title,
            summary = summary,
            checked = checked,
            onCheckedChange = onCheckedChange,
            startAction = leading,
            enabled = enabled,
            modifier = modifier,
        )
    } else {
        GroupedSwitchRow(
            title = title,
            summary = summary,
            checked = checked,
            onCheckedChange = onCheckedChange,
            position = position,
            modifier = modifier,
        )
    }
}

/** 单选偏好行：Miuix 下使用 `RadioButtonPreference`。 */
@Composable
internal fun AdaptiveRadioRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        RadioButtonPreference(
            title = title,
            summary = summary,
            selected = selected,
            onClick = onClick,
            startAction = leading,
            enabled = enabled,
            modifier = modifier,
        )
    } else {
        GroupedRow(
            title = title,
            summary = summary,
            position = Position.Middle,
            leading = leading,
            trailing = {
                androidx.compose.material3.RadioButton(
                    selected = selected,
                    onClick = if (enabled) onClick else null,
                    enabled = enabled,
                )
            },
            onClick = if (enabled) onClick else null,
            modifier = modifier,
        )
    }
}

/** 多选框偏好行：Miuix 下使用 `CheckboxPreference`。 */
@Composable
internal fun AdaptiveCheckboxRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    position: Position = Position.Middle,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        CheckboxPreference(
            title = title,
            summary = summary,
            checked = checked,
            onCheckedChange = onCheckedChange,
            startAction = leading,
            enabled = enabled,
            modifier = modifier,
        )
    } else {
        GroupedRow(
            title = title,
            summary = summary,
            position = position,
            leading = leading,
            trailing = {
                androidx.compose.material3.Checkbox(
                    checked = checked,
                    onCheckedChange = if (enabled) onCheckedChange else null,
                    enabled = enabled,
                )
            },
            onClick = if (enabled) ({ onCheckedChange(!checked) }) else null,
            modifier = modifier,
        )
    }
}

/** 下拉偏好行：Miuix 下使用原生 `WindowDropdownPreference`。 */
@Composable
internal fun AdaptiveDropdownRow(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        WindowDropdownPreference(
            items = items,
            selectedIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)),
            title = title,
            summary = summary,
            enabled = enabled,
            onSelectedIndexChange = onSelectedIndexChange,
            modifier = modifier,
        )
    } else {
        GroupedRow(
            title = title,
            summary = items.getOrNull(selectedIndex) ?: summary,
            position = Position.Alone,
            onClick = null,
            modifier = modifier,
        )
    }
}

/** 独立列表卡片表面（替换 `floret-kit` 的 `GroupedSurface`）。 */
@Composable
internal fun AdaptiveSurface(
    position: Position,
    modifier: Modifier = Modifier,
    insideMargin: PaddingValues = PaddingValues(0.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixCard(
            modifier = modifier.fillMaxWidth(),
            cornerRadius = MiuixCardDefaults.CornerRadius,
            insideMargin = insideMargin,
            onClick = onClick,
            content = content,
        )
    } else {
        GroupedSurface(
            position = position,
            modifier = modifier,
            onClick = onClick,
            content = {
                androidx.compose.foundation.layout.Column(content = content)
            },
        )
    }
}
