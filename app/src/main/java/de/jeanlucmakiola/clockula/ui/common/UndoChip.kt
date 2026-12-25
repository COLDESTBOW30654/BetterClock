package de.jeanlucmakiola.clockula.ui.common

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.shapes.Capsule
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.components.SnackChip
import de.jeanlucmakiola.floret.components.SnackChipHeight
import de.jeanlucmakiola.floret.components.SnackChipMargin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Shows [pending]'s "deleted · Undo" as the family's [SnackChip], in a
 * FAB-height band along the bottom edge, and reports its one answer: [onUndo]
 * for the action, [onExpired] for anything else.
 *
 * Keyed on the deletion, so a newer one replaces the chip on screen and the
 * older delete stands. A chip the screen *leaves* unanswered (another tab, a
 * pushed screen such as Settings, the activity finishing) counts as expired:
 * an Undo held back and offered again later would restore a snapshot from
 * minutes or hours ago, out of any context. A rotation is the one exception —
 * the activity comes straight back and shows the chip again. A deletion that
 * was offered while no screen was there to show it, and is [isStale] by the
 * time one is, expires without a chip.
 *
 * The chip carries no timer of its own, so the window is a long snackbar's,
 * stretched the way the accessibility settings ask. [endClearance] is what the
 * band keeps free at its end for a FAB sharing it.
 */
@Composable
internal fun <T : Any> UndoChipBand(
    pending: T?,
    message: String,
    onUndo: (T) -> Unit,
    onExpired: (T) -> Unit,
    isStale: (T) -> Boolean,
    onShown: (T) -> Unit,
    modifier: Modifier = Modifier,
    endClearance: Dp = 0.dp,
) {
    val activity = LocalActivity.current
    val accessibility = LocalAccessibilityManager.current
    val currentMessage by rememberUpdatedState(message)
    val currentOnUndo by rememberUpdatedState(onUndo)
    val currentOnExpired by rememberUpdatedState(onExpired)
    // Kept after the chip hides, so its exit animation still has words in it:
    // the message is built from the deletion, which an Undo clears at once.
    var shownMessage by remember { mutableStateOf("") }
    // Non-null exactly while an Undo is on offer; the action completes it.
    var offer by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }
    LaunchedEffect(pending) {
        val deleted = pending ?: return@LaunchedEffect
        if (isStale(deleted)) {
            currentOnExpired(deleted)
            return@LaunchedEffect
        }
        onShown(deleted)
        val tapped = CompletableDeferred<Unit>()
        shownMessage = currentMessage
        offer = tapped
        val window = accessibility?.calculateRecommendedTimeoutMillis(
            UNDO_WINDOW_MILLIS,
            containsIcons = false,
            containsText = true,
            containsControls = true,
        ) ?: UNDO_WINDOW_MILLIS
        val undone = try {
            withTimeoutOrNull(window) { tapped.await() } != null
        } catch (cancelled: CancellationException) {
            if (activity?.isChangingConfigurations != true) currentOnExpired(deleted)
            throw cancelled
        } finally {
            if (offer === tapped) offer = null
        }
        if (undone) currentOnUndo(deleted) else currentOnExpired(deleted)
    }
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val undoLabel = stringResource(R.string.action_undo)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = SnackChipMargin, end = SnackChipMargin, bottom = SnackChipMargin)
            .height(SnackChipHeight),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (isMiuix) {
            val shape = Capsule()
            AnimatedVisibility(visible = offer != null, enter = fadeIn(), exit = fadeOut()) {
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .widthIn(max = (maxWidth - endClearance).coerceAtLeast(0.dp))
                        .clip(shape)
                        .background(MiuixTheme.colorScheme.surfaceContainerHighest, shape)
                        .border(
                            width = 0.75.dp,
                            color = MiuixTheme.colorScheme.outline.copy(alpha = 0.14f),
                            shape = shape,
                        )
                        .padding(start = 20.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MiuixText(
                        text = shownMessage,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    MiuixText(
                        text = undoLabel,
                        style = MiuixTheme.textStyles.body2,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(shape)
                            .clickable { offer?.complete(Unit) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        } else {
            SnackChip(
                visible = offer != null,
                message = shownMessage,
                modifier = Modifier.fillMaxHeight(),
                actionLabel = undoLabel,
                onAction = { offer?.complete(Unit) },
                maxWidth = maxWidth - endClearance,
                color = MaterialTheme.colorScheme.secondaryContainer,
            )
        }
    }
}

/** A long snackbar's window. */
private const val UNDO_WINDOW_MILLIS = 10_000L
