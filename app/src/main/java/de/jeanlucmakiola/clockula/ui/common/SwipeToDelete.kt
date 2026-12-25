package de.jeanlucmakiola.clockula.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.time.Duration.Companion.seconds

/**
 * A card the user can swipe away towards the **end** edge to delete.
 *
 * Hand-rolled rather than M3's `SwipeToDismissBox`, because the tabs are pages
 * of a `HorizontalPager` and the box claims a horizontal drag in *both*
 * directions, even one it has no anchor for. Here only the start-to-end drag
 * is claimed. The end-to-start one is left unconsumed for the pager, so a
 * swipe across a card still changes tab. Start-to-end is also the pager's
 * "previous tab" direction, which on the first tab goes nowhere, so the two
 * gestures never compete for the same drag.
 *
 * The gesture is never the only way: the caller still owes a screen reader a
 * "Delete" custom action on the card itself.
 */
@Composable
internal fun SwipeToDelete(
    onDelete: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val currentOnDelete by rememberUpdatedState(onDelete)
    val currentEnabled by rememberUpdatedState(enabled)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val settleSpec = if (isMiuix) {
        spring(dampingRatio = 0.85f, stiffness = 380f)
    } else {
        MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    }
    // +1 when "towards the end" is rightwards, -1 when it is leftwards.
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
    val flingVelocity = with(LocalDensity.current) { FlingVelocity.toPx() }

    // How far the card has travelled towards the end edge: 0 at rest, never negative.
    // Bounded below, so the settle spring cannot overshoot the card past its rest.
    val travel = remember { Animatable(0f).apply { updateBounds(lowerBound = 0f) } }
    var width by remember { mutableIntStateOf(0) }
    // Derived, so a drag recomposes this once as the red appears, not per frame.
    val revealed by remember { derivedStateOf { travel.value > 0f } }

    // Disabled (or re-enabled) mid-drag or mid-settle: the gesture that would
    // have brought the card home is gone, and so is any settle a quick flip
    // back just cancelled, so it comes home on its own.
    LaunchedEffect(enabled) {
        if (travel.value > 0f) travel.animateTo(0f, settleSpec)
    }

    Box(
        modifier = modifier
            .onSizeChanged { width = it.width }
            .pointerInput(direction, flingVelocity, enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Thrown away and waiting to leave the list: not a card to swipe.
                    if (travel.value >= width) return@awaitEachGesture
                    val velocity = VelocityTracker()
                    velocity.addPointerInputChange(down)
                    var slopOvershoot = 0f
                    val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
                        // Unconsumed, the detection keeps waiting and the pager
                        // gets its chance at the same drag.
                        if (overSlop * direction > 0f) {
                            change.consume()
                            slopOvershoot = overSlop * direction
                        }
                    } ?: return@awaitEachGesture
                    velocity.addPointerInputChange(start)

                    // Accumulated here, not read back from [travel]: a snap is
                    // launched, so the next delta can arrive before it lands.
                    var position = (travel.value + slopOvershoot).coerceIn(0f, width.toFloat())
                    var armed = position >= width * DeleteFraction
                    val released = horizontalDrag(start.id) { change ->
                        velocity.addPointerInputChange(change)
                        position = (position + change.positionChange().x * direction)
                            .coerceIn(0f, width.toFloat())
                        val nowArmed = position >= width * DeleteFraction
                        // One tick as the release would start to delete, so the
                        // threshold is felt rather than guessed at.
                        if (nowArmed && !armed) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                        armed = nowArmed
                        val target = position
                        scope.launch { travel.snapTo(target) }
                        change.consume()
                    }

                    // A fling decides on its own, either way: a card thrown back
                    // towards the start is kept however far it had gone.
                    val towardsEnd = velocity.calculateVelocity().x * direction
                    val delete = when {
                        // Cancelled rather than let go (a ring screen opening
                        // on top, the shade pulled): nothing was decided.
                        !released -> false
                        towardsEnd >= flingVelocity -> position > 0f
                        towardsEnd <= -flingVelocity -> false
                        else -> armed
                    }
                    scope.launch {
                        if (width > 0 && delete) {
                            // Past its own width: the card sits inset from the
                            // edge, and stopping at its width would leave a sliver.
                            travel.animateTo(width * ThrowFraction, settleSpec)
                            // Re-read after the animation: the card may have been
                            // disabled meanwhile (its alarm started ringing).
                            if (currentEnabled) currentOnDelete()
                            // Normally the row has left the list long before this.
                            // If it is still here (the delete found nothing, or an
                            // Undo brought the same item back), it slides home
                            // rather than staying off-screen over the red.
                            delay(RestoreAfter)
                            travel.animateTo(0f, settleSpec)
                        } else {
                            travel.animateTo(0f, settleSpec)
                        }
                    }
                }
            },
    ) {
        if (revealed) {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .matchParentSize()
                    .clip(shape)
                    .background(
                        if (isMiuix) MiuixTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.errorContainer,
                    ),
            ) {
                AdaptiveIcon(
                    imageVector = AppIcons.delete(),
                    // The card's own custom action is what a screen reader
                    // hears; this glyph only names what the swipe is doing.
                    contentDescription = null,
                    tint = if (isMiuix) MiuixTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(start = 24.dp),
                )
            }
        }
        Box(Modifier.graphicsLayer { translationX = travel.value * direction }) {
            content()
        }
    }
}

/** How far a deleted card is thrown, as a share of its width, to clear the screen edge. */
private const val ThrowFraction = 1.25f

/** Past this share of the card's width, letting go deletes. */
private const val DeleteFraction = 0.4f

/** A fling at least this fast deletes (towards the end) or keeps (back), however far the drag. */
private val FlingVelocity = 800.dp

/** How long a deleted card waits to have left the list before it slides back. */
private val RestoreAfter = 1.seconds
