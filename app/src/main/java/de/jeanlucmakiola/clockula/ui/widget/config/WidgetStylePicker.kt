package de.jeanlucmakiola.clockula.ui.widget.config

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.AdaptiveFullScreenPicker
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.common.MiuixHorizontalInset
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.components.GroupedListInset
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * A full-bleed style picker: one large, live preview per option with its name
 * centred below — the layout a visual choice needs (`FullScreenPicker`'s third,
 * richest rung), rather than a row-plus-summary list a reader has to imagine.
 * The selected option carries a tonal highlight; tapping any option selects it
 * and closes the picker immediately, same as [de.jeanlucmakiola.floret.components.OptionPicker].
 */
@Composable
fun <T> WidgetStylePicker(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    preview: @Composable (T) -> Unit,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    AdaptiveFullScreenPicker(title = title, onDismiss = onDismiss) {
        options.forEach { option ->
            val isSelected = option == selected
            val shape = RoundedCornerShape(if (isMiuix) 20.dp else 28.dp)
            val bgModifier = when {
                isMiuix && isSelected -> Modifier
                    .background(MiuixTheme.colorScheme.surfaceContainer, shape)
                    .border(1.5.dp, MiuixTheme.colorScheme.primary, shape)
                isMiuix -> Modifier.background(MiuixTheme.colorScheme.surfaceContainer, shape)
                isSelected -> Modifier.background(MaterialTheme.colorScheme.secondaryContainer, shape)
                else -> Modifier
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isMiuix) MiuixHorizontalInset else GroupedListInset, vertical = 8.dp)
                    .clip(shape)
                    .then(bgModifier)
                    .clickable {
                        onSelect(option)
                        onDismiss()
                    }
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                preview(option)
                Spacer(Modifier.height(10.dp))
                AdaptiveText(
                    text = label(option),
                    style = if (isMiuix) MiuixTheme.textStyles.body1 else MaterialTheme.typography.titleMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = when {
                        isMiuix && isSelected -> MiuixTheme.colorScheme.primary
                        isMiuix -> MiuixTheme.colorScheme.onSurface
                        isSelected -> MaterialTheme.colorScheme.onSecondaryContainer
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                )
            }
        }
    }
}
