package de.jeanlucmakiola.clockula.ui.common

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.floret.identity.rememberReduceMotion
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/**
 * 符合 Android 14–17 Predictive Back 规范的预测性返回修饰符（不修改 `floret-kit/` 子模块）：
 * - 按滑出边缘动态切换 `TransformOrigin`（从左滑出锚定右侧 `0.85f`，从右滑出锚定左侧 `0.15f`）；
 * - 跟手缩放（`1.0 -> 0.90`）、水平位移（`±28.dp`）、垂直轻量阻尼偏移（基于初始 `touchY`，钳制在 `±12.dp`）
 *   以及圆角平滑过渡（`0 -> 32.dp`）；
 * - 减弱动态效果（`rememberReduceMotion()`）下跳过几何形变，仅保留返回语义；
 * - 取消手势时使用弹性 `spring` 回弹，提交时保持缩小状态无缝衔接 `NavHost` 退场。
 */
@Composable
fun Modifier.appPredictiveBack(
    onBack: () -> Unit,
    enabled: Boolean = true,
    visible: Boolean? = null,
    reduceMotion: Boolean = rememberReduceMotion(),
): Modifier {
    val progress = remember { Animatable(0f) }
    var fromLeftEdge by remember { mutableStateOf(true) }
    var startTouchY by remember { mutableFloatStateOf(Float.NaN) }
    var verticalDeltaPx by remember { mutableFloatStateOf(0f) }
    val currentVisible by rememberUpdatedState(visible)
    val currentOnBack by rememberUpdatedState(onBack)

    LaunchedEffect(visible) {
        if (visible == true) {
            progress.snapTo(0f)
            startTouchY = Float.NaN
            verticalDeltaPx = 0f
        }
    }

    PredictiveBackHandler(enabled = enabled && visible != false) { events ->
        try {
            events.collect { event ->
                fromLeftEdge = event.swipeEdge == BackEventCompat.EDGE_LEFT
                if (startTouchY.isNaN()) startTouchY = event.touchY
                verticalDeltaPx = (event.touchY - startTouchY) * VERTICAL_DRAG_FACTOR
                progress.snapTo(FastOutSlowInEasing.transform(event.progress))
            }
            currentOnBack()
            if (currentVisible == null) {
                delay(COMMIT_SETTLE_DELAY_MILLIS)
                progress.snapTo(0f)
                startTouchY = Float.NaN
                verticalDeltaPx = 0f
            } else {
                repeat(2) { withFrameNanos { } }
                if (currentVisible == true) {
                    progress.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow))
                    startTouchY = Float.NaN
                    verticalDeltaPx = 0f
                }
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                progress.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium))
                startTouchY = Float.NaN
                verticalDeltaPx = 0f
            }
            throw e
        }
    }

    if (reduceMotion) return this
    return this.graphicsLayer {
        val p = progress.value
        val scale = 1f - MAX_SHRINK_FRACTION * p
        scaleX = scale
        scaleY = scale
        transformOrigin = TransformOrigin(
            pivotFractionX = if (fromLeftEdge) 0.85f else 0.15f,
            pivotFractionY = 0.5f,
        )
        translationX = (if (fromLeftEdge) 1f else -1f) * 28.dp.toPx() * p
        val maxY = 12.dp.toPx()
        translationY = verticalDeltaPx.coerceIn(-maxY, maxY) * p
        shape = RoundedCornerShape(32.dp.toPx() * p)
        clip = p > 0f
    }
}

/** 推入新页面时的前景进入动效（减弱动态效果下仅淡入）。 */
fun predictivePushEnter(reduceMotion: Boolean): EnterTransition =
    if (reduceMotion) {
        fadeIn(tween(DURATION_SHORT_MS))
    } else {
        fadeIn(tween(DURATION_ENTER_MS, easing = FastOutSlowInEasing)) +
            scaleIn(
                animationSpec = tween(DURATION_ENTER_MS, easing = FastOutSlowInEasing),
                initialScale = 0.96f,
            )
    }

/** 推入新页面时的背景退场动效（轻微缩小营造纵深）。 */
fun predictivePushExit(reduceMotion: Boolean): ExitTransition =
    if (reduceMotion) {
        fadeOut(tween(DURATION_SHORT_MS))
    } else {
        fadeOut(tween(DURATION_EXIT_MS, easing = FastOutSlowInEasing)) +
            scaleOut(
                animationSpec = tween(DURATION_EXIT_MS, easing = FastOutSlowInEasing),
                targetScale = 0.95f,
            )
    }

/** 返回时背景页视差恢复进入动效。 */
fun predictivePopEnter(reduceMotion: Boolean): EnterTransition =
    if (reduceMotion) {
        fadeIn(tween(DURATION_SHORT_MS))
    } else {
        fadeIn(tween(DURATION_POP_MS, easing = FastOutSlowInEasing)) +
            scaleIn(
                animationSpec = tween(DURATION_POP_MS, easing = FastOutSlowInEasing),
                initialScale = 0.95f,
            )
    }

/** 返回时前景页保持 0.90 缩放衔接淡出，消除松手回弹跳变。 */
fun predictivePopExit(reduceMotion: Boolean): ExitTransition =
    if (reduceMotion) {
        fadeOut(tween(DURATION_SHORT_MS))
    } else {
        fadeOut(tween(DURATION_POP_MS, easing = FastOutSlowInEasing)) +
            scaleOut(
                animationSpec = tween(DURATION_POP_MS, easing = FastOutSlowInEasing),
                targetScale = 0.90f,
            )
    }

private const val MAX_SHRINK_FRACTION = 0.10f
private const val VERTICAL_DRAG_FACTOR = 0.12f
private const val COMMIT_SETTLE_DELAY_MILLIS = 450L
private const val DURATION_SHORT_MS = 140
private const val DURATION_ENTER_MS = 240
private const val DURATION_EXIT_MS = 200
private const val DURATION_POP_MS = 210
