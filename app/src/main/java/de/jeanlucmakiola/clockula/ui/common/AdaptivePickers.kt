package de.jeanlucmakiola.clockula.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.components.FullScreenPicker
import de.jeanlucmakiola.floret.components.OptionPicker
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowBottomSheet
import top.yukonga.miuix.kmp.window.WindowDialog

/**
 * 自适应单选弹窗（替代 `floret-kit` 的 `OptionPicker`）：
 * - `Miuix` 模式使用 `WindowDialog` + `RadioButtonPreference`，点选即应用并关闭。
 * - `MD3` 模式沿用 `OptionPicker`。
 */
@Composable
internal fun <T> AdaptiveOptionPicker(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    summary: (@Composable (T) -> String?)? = null,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        WindowDialog(
            show = true,
            title = title,
            onDismissRequest = onDismiss,
            backgroundColor = MiuixTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    MiuixCard(
                        cornerRadius = MiuixCardDefaults.CornerRadius,
                        colors = MiuixCardDefaults.defaultColors(color = MiuixTheme.colorScheme.surfaceContainer),
                    ) {
                        options.forEach { option ->
                            RadioButtonPreference(
                                title = label(option),
                                summary = summary?.invoke(option),
                                selected = option == selected,
                                onClick = {
                                    onSelect(option)
                                    onDismiss()
                                },
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    AdaptiveTextButton(
                        text = stringResource(R.string.action_cancel),
                        onClick = onDismiss,
                    )
                }
            }
        }
    } else {
        OptionPicker(
            title = title,
            options = options,
            selected = selected,
            label = label,
            summary = summary ?: { null },
            onSelect = onSelect,
            onDismiss = onDismiss,
        )
    }
}

/**
 * 自适应全屏/底部面板选择器（替代 `floret-kit` 的 `FullScreenPicker`）：
 * - `Miuix` 模式使用原生 `WindowBottomSheet`，保持 HyperOS 抽屉交互与顶栏关闭按钮。
 * - `MD3` 模式沿用 `FullScreenPicker`。
 */
@Composable
internal fun AdaptiveFullScreenPicker(
    title: String,
    onDismiss: () -> Unit,
    predictiveBack: Boolean = false,
    scrollable: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        WindowBottomSheet(
            show = true,
            title = title,
            backgroundColor = MiuixTheme.colorScheme.surfaceContainerHigh,
            onDismissRequest = onDismiss,
            enableNestedScroll = !scrollable,
            startAction = {
                AdaptiveIconButton(onClick = onDismiss) {
                    AdaptiveIcon(
                        imageVector = AppIcons.close(),
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }
            },
            endAction = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            },
        ) {
            val colMod = Modifier
                .fillMaxWidth()
                .let { if (scrollable) it.verticalScroll(rememberScrollState()) else it }
                .padding(bottom = 24.dp)
            Column(
                modifier = colMod,
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content,
            )
        }
    } else {
        FullScreenPicker(
            title = title,
            onDismiss = onDismiss,
            predictiveBack = predictiveBack,
            scrollable = scrollable,
            actions = actions,
            content = content,
        )
    }
}
