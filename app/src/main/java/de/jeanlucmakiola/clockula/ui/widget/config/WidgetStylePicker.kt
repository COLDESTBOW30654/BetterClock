package de.jeanlucmakiola.clockula.ui.widget.config

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.floret.components.FullScreenPicker
import de.jeanlucmakiola.floret.components.GroupedListInset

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
    FullScreenPicker(title = title, onDismiss = onDismiss) {
        options.forEach { option ->
            val isSelected = option == selected
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = GroupedListInset, vertical = 10.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .let { if (isSelected) it.background(MaterialTheme.colorScheme.secondaryContainer) else it }
                    .clickable {
                        onSelect(option)
                        onDismiss()
                    }
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                preview(option)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = label(option),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
