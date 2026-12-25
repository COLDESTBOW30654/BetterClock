package de.jeanlucmakiola.clockula.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.shapes.Capsule
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.components.BusyIndicator
import de.jeanlucmakiola.floret.components.ConnectedChoiceRow
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Checkbox as MiuixCheckbox
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator as MiuixCircularProgressIndicator
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixHorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator as MiuixInfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator as MiuixLinearProgressIndicator
import top.yukonga.miuix.kmp.basic.RadioButton as MiuixRadioButton
import top.yukonga.miuix.kmp.basic.Switch as MiuixSwitch
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 自适应文本。 */
@Composable
internal fun AdaptiveText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle? = null,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    softWrap: Boolean = true,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixText(
            text = text,
            modifier = modifier,
            color = color,
            style = style ?: MiuixTheme.textStyles.main,
            fontWeight = fontWeight,
            textAlign = textAlign,
            maxLines = maxLines,
            softWrap = softWrap,
            overflow = overflow,
        )
    } else {
        Text(
            text = text,
            modifier = modifier,
            color = color,
            style = style ?: MaterialTheme.typography.bodyLarge,
            fontWeight = fontWeight,
            textAlign = textAlign,
            maxLines = maxLines,
            softWrap = softWrap,
            overflow = overflow,
        )
    }
}

/** 自适应矢量图标。 */
@Composable
internal fun AdaptiveIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixIcon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            modifier = modifier,
            tint = if (tint != Color.Unspecified) tint else MiuixTheme.colorScheme.onSurface,
        )
    } else {
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            modifier = modifier,
            tint = if (tint != Color.Unspecified) tint else LocalContentColor.current,
        )
    }
}

/** 自适应开关。 */
@Composable
internal fun AdaptiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            enabled = enabled,
        )
    } else {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            enabled = enabled,
        )
    }
}

/** 自适应复选框。 */
@Composable
internal fun AdaptiveCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixCheckbox(
            state = ToggleableState(checked),
            onClick = { onCheckedChange(!checked) },
            modifier = modifier,
            enabled = enabled,
        )
    } else {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            enabled = enabled,
        )
    }
}

/** 自适应单选按钮。 */
@Composable
internal fun AdaptiveRadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixRadioButton(
            selected = selected,
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
        )
    } else {
        RadioButton(
            selected = selected,
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
        )
    }
}

/** 自适应主按钮。 */
@Composable
internal fun AdaptiveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    contentPadding: PaddingValues = MiuixButtonDefaults.InsideMargin,
    content: @Composable RowScope.() -> Unit,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = if (primary) {
                MiuixButtonDefaults.buttonColorsPrimary()
            } else {
                MiuixButtonDefaults.buttonColors()
            },
            insideMargin = contentPadding,
            content = content,
        )
    } else {
        Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            contentPadding = contentPadding,
            content = content,
        )
    }
}

/** 自适应文字按钮（Miuix 下使用 `TextButton(text, onClick)` 规范样式）。 */
@Composable
internal fun AdaptiveTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixTextButton(
            text = text,
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = if (primary) {
                MiuixButtonDefaults.textButtonColorsPrimary()
            } else {
                MiuixButtonDefaults.textButtonColors()
            },
        )
    } else {
        TextButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
        ) {
            Text(text)
        }
    }
}

/** 自适应图标按钮。 */
@Composable
internal fun AdaptiveIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixIconButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            content = content,
        )
    } else {
        IconButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            content = content,
        )
    }
}

/** 自适应文本输入框。 */
@Composable
internal fun AdaptiveTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "",
    singleLine: Boolean = true,
    enabled: Boolean = true,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            label = label,
            useLabelAsPlaceholder = true,
            enabled = enabled,
            singleLine = singleLine,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
        )
    } else {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            label = if (label.isNotEmpty()) ({ Text(label) }) else null,
            singleLine = singleLine,
            enabled = enabled,
            isError = isError,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
        )
    }
}

/** 自适应分段选择条（Miuix 下使用 `TabRowWithContour`，MD3 下沿用 `ConnectedChoiceRow`）。 */
@Composable
internal fun <T> AdaptiveChoiceRow(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        val labels = options.map { label(it) }
        val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
        TabRowWithContour(
            tabs = labels,
            selectedTabIndex = selectedIndex,
            onTabSelected = { index -> options.getOrNull(index)?.let(onSelect) },
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = MiuixHorizontalInset),
        )
    } else {
        ConnectedChoiceRow(
            options = options,
            selected = selected,
            label = label,
            onSelect = onSelect,
            modifier = modifier,
        )
    }
}

/** 自适应线性进度条。 */
@Composable
internal fun AdaptiveLinearProgress(
    progress: Float?,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixLinearProgressIndicator(
            modifier = modifier,
            progress = progress,
            height = height,
        )
    } else {
        if (progress != null) {
            LinearProgressIndicator(progress = { progress }, modifier = modifier)
        } else {
            LinearProgressIndicator(modifier = modifier)
        }
    }
}

/** 自适应圆形进度指示器。 */
@Composable
internal fun AdaptiveCircularProgress(
    progress: Float?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    strokeWidth: Dp = 3.dp,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        if (progress != null) {
            MiuixCircularProgressIndicator(
                modifier = modifier,
                progress = progress,
                size = size,
                strokeWidth = strokeWidth,
            )
        } else {
            MiuixInfiniteProgressIndicator(
                modifier = modifier.size(size),
                size = size,
                strokeWidth = strokeWidth,
            )
        }
    } else {
        if (progress != null) {
            CircularProgressIndicator(
                progress = { progress },
                modifier = modifier.size(size),
                strokeWidth = strokeWidth,
            )
        } else {
            CircularProgressIndicator(
                modifier = modifier.size(size),
                strokeWidth = strokeWidth,
            )
        }
    }
}

/** 自适应加载动画（替代 `floret-kit` 的 `BusyIndicator`）。 */
@Composable
internal fun AdaptiveBusyIndicator(modifier: Modifier = Modifier) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixInfiniteProgressIndicator(modifier = modifier)
    } else {
        BusyIndicator(modifier = modifier)
    }
}

/** 自适应筛选胶囊芯片（Miuix 下为 HyperOS 胶囊，MD3 下为 `FilterChip`）。 */
@Composable
internal fun AdaptiveChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        val bg = if (selected) {
            MiuixTheme.colorScheme.primary
        } else {
            MiuixTheme.colorScheme.surfaceContainerHigh
        }
        val fg = if (selected) {
            MiuixTheme.colorScheme.onPrimary
        } else {
            MiuixTheme.colorScheme.onSurface
        }
        val shape = Capsule()
        Box(
            modifier = modifier
                .clip(shape)
                .background(bg, shape)
                .border(
                    width = 0.75.dp,
                    color = if (selected) bg else MiuixTheme.colorScheme.outline.copy(alpha = 0.16f),
                    shape = shape,
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            MiuixText(
                text = label,
                style = MiuixTheme.textStyles.footnote1,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = fg,
                maxLines = 1,
            )
        }
    } else {
        FilterChip(
            selected = selected,
            onClick = onClick,
            label = { Text(label) },
            modifier = modifier,
        )
    }
}

/** 自适应水平分隔线。 */
@Composable
internal fun AdaptiveDivider(modifier: Modifier = Modifier) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixHorizontalDivider(modifier = modifier)
    } else {
        HorizontalDivider(modifier = modifier)
    }
}
