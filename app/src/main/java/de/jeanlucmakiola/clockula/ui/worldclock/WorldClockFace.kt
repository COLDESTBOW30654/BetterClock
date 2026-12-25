package de.jeanlucmakiola.clockula.ui.worldclock

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.domain.worldclock.AnalogFace
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.identity.rememberReduceMotion
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalTime

/**
 * The app's one deliberate showpiece: a `MaterialShapes.Circle`↔`Sunny` dial
 * whose morph progress is [dayFraction], twelve hour marks and two hands, or
 * three with [showSecondHand] — the world clock's "show seconds" (#23). Without
 * it the tab ticks once a minute, and a second hand there would stand still.
 *
 * The morph carries **information**, which is the whole reason it is here
 * (`docs/PLAN.md` §8, D5): a plain circle in the middle of the night there, a
 * sun at midday. "Is it the middle of the night where they are" is precisely
 * the question a world clock exists to answer, and answering it with shape
 * rather than a third line of text is what "refinement comes from shape,
 * colour, space and motion" means. M7 refused a decorative arc on the stopwatch
 * for the mirror-image reason: there, there was nothing to be a fraction of.
 *
 * Scheme tokens only, no literal colour. The face is hidden from screen
 * readers: the time readout under it says the same time as text, so
 * describing the face as well would read the time twice.
 *
 * The screen saver reuses it at its own size (a [modifier] size wins over
 * the hero size) and without the second hand: it redraws once a minute, and
 * a second hand that only moved once a minute would be a broken one.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun WorldClockFace(
    time: LocalTime,
    dayFraction: Float,
    showSecondHand: Boolean,
    modifier: Modifier = Modifier,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        val dialBg = MiuixTheme.colorScheme.surfaceContainer
        val ringColor = MiuixTheme.colorScheme.outline.copy(alpha = 0.24f)
        val markColor = MiuixTheme.colorScheme.onSurface
        val accentColor = MiuixTheme.colorScheme.primary
        Canvas(
            modifier = modifier
                .size(WorldClockDefaults.HeroFaceSize)
                .clearAndSetSemantics {},
        ) {
            val radius = size.minDimension / 2f
            drawCircle(color = dialBg, radius = radius, center = center)
            drawCircle(color = ringColor, radius = radius - 1.dp.toPx(), center = center, style = Stroke(width = 1.5.dp.toPx()))
            drawTicks(markColor)
            drawHands(time, showSecondHand, markColor, accentColor)
        }
        return
    }
    val dialColor = MaterialTheme.colorScheme.secondaryContainer
    val markColor = MaterialTheme.colorScheme.onSecondaryContainer
    val accentColor = MaterialTheme.colorScheme.primary
    val reduceMotion = rememberReduceMotion()

    // Built once and the path re-derived into a reused Path per frame: the
    // morph itself is geometry, not state, and allocating one a frame would be
    // sixty throwaway objects a second.
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Sunny) }
    val dialPath = remember { Path() }
    val dialMatrix = remember { Matrix() }

    // Reduce motion touches the morph, not the hands: the second hand, when
    // shown, is a discrete position change carrying information, and a clock
    // whose second hand stops is a broken clock (D19).
    val progress by animateFloatAsState(
        targetValue = dayFraction,
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            MaterialTheme.motionScheme.slowSpatialSpec()
        },
        label = "dayNight",
    )

    Canvas(
        modifier = modifier
            .size(WorldClockDefaults.HeroFaceSize)
            .clearAndSetSemantics {},
    ) {
        drawDial(morph, progress, dialPath, dialMatrix, dialColor)
        drawTicks(markColor)
        drawHands(time, showSecondHand, markColor, accentColor)
    }
}

/**
 * The morphing dial, fitted onto the face. The shape library works in its own
 * normalised space, so the path is measured and mapped rather than assumed —
 * a morph's bounds move as it travels between two shapes, and a hard-coded
 * scale would make the sun breathe.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun DrawScope.drawDial(morph: Morph, progress: Float, path: Path, matrix: Matrix, color: Color) {
    path.rewind()
    morph.toPath(progress, path)
    val bounds = path.getBounds()
    val extent = maxOf(bounds.width, bounds.height)
    if (extent <= 0f) return
    matrix.reset()
    matrix.translate(center.x, center.y)
    matrix.scale(size.minDimension / extent, size.minDimension / extent)
    matrix.translate(-bounds.center.x, -bounds.center.y)
    path.transform(matrix)
    drawPath(path, color)
}

private fun DrawScope.drawTicks(color: Color) {
    val radius = size.minDimension / 2f
    val width = 2.dp.toPx()
    AnalogFace.tickAngles.forEachIndexed { index, angle ->
        val length = if (AnalogFace.isQuarterTick(index)) radius * 0.14f else radius * 0.08f
        val outer = radius * 0.86f
        rotate(angle) {
            drawLine(
                // Reduced alpha: the marks orient the eye, the hands carry the
                // reading, and both in full strength would fight.
                color = color.copy(alpha = if (AnalogFace.isQuarterTick(index)) 0.7f else 0.4f),
                start = center + Offset(0f, -outer),
                end = center + Offset(0f, -outer + length),
                strokeWidth = width,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.drawHands(time: LocalTime, showSecondHand: Boolean, handColor: Color, accentColor: Color) {
    val radius = size.minDimension / 2f
    hand(AnalogFace.hourAngle(time), radius * 0.46f, 5.dp.toPx(), handColor)
    hand(AnalogFace.minuteAngle(time), radius * 0.68f, 4.dp.toPx(), handColor)
    if (showSecondHand) {
        hand(AnalogFace.secondAngle(time), radius * 0.74f, 2.dp.toPx(), accentColor)
    }
    drawCircle(accentColor, radius = 4.dp.toPx(), center = center)
    drawCircle(handColor, radius = 2.dp.toPx(), center = center, style = Stroke(width = 1.dp.toPx()))
}

private fun DrawScope.hand(angle: Float, length: Float, width: Float, color: Color) {
    rotate(angle) {
        drawLine(
            color = color,
            // A short tail past the centre, as a real hand is balanced.
            start = center + Offset(0f, length * 0.12f),
            end = center + Offset(0f, -length),
            strokeWidth = width,
            cap = StrokeCap.Round,
        )
    }
}
