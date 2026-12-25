package de.jeanlucmakiola.clockula.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle

/** A press response that leaves neighboring button widths unchanged. */
@Composable
internal fun Modifier.pressMotion(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val scale by animateFloatAsState(
        targetValue = if (pressed) 1.04f else 1f,
        animationSpec = if (isMiuix) spring(dampingRatio = 0.8f, stiffness = 500f) else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "button press",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}
