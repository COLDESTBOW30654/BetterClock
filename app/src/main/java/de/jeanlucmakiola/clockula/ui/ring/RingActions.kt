package de.jeanlucmakiola.clockula.ui.ring

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * The ring screens' buttons, stacked and full width at the M3 Expressive
 * medium height (#41): a half-awake thumb hits a 56dp bar far more surely
 * than a pair of standard pills side by side. The main action is on top.
 */
@Composable
internal fun RingActions(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.widthIn(max = RingActionsMaxWidth).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/** The main action: filled. */
@Composable
internal fun RingPrimaryAction(text: String, onClick: () -> Unit) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixButton(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            cornerRadius = 16.dp,
            colors = MiuixButtonDefaults.buttonColorsPrimary(),
        ) {
            MiuixText(
                text = text,
                style = MiuixTheme.textStyles.headline1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onPrimary,
            )
        }
    } else {
        Button(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().heightIn(min = ButtonDefaults.MediumContainerHeight),
            contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight),
        ) {
            Text(text, style = ButtonDefaults.textStyleFor(ButtonDefaults.MediumContainerHeight))
        }
    }
}

/** The other action: outlined (MD3) or neutral filled (Miuix), the same size so it is as easy to hit. */
@Composable
internal fun RingSecondaryAction(text: String, onClick: () -> Unit) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixButton(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            cornerRadius = 16.dp,
            colors = MiuixButtonDefaults.buttonColors(),
        ) {
            MiuixText(
                text = text,
                style = MiuixTheme.textStyles.headline1,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurface,
            )
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().heightIn(min = ButtonDefaults.MediumContainerHeight),
            contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight),
        ) {
            Text(text, style = ButtonDefaults.textStyleFor(ButtonDefaults.MediumContainerHeight))
        }
    }
}

/** Wide enough for any label, narrow enough to stay a column on a tablet. */
private val RingActionsMaxWidth = 360.dp
