package de.jeanlucmakiola.clockula.ui.blocks

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAction
import de.jeanlucmakiola.clockula.domain.repeat.GlobalStatement
import de.jeanlucmakiola.clockula.domain.repeat.NumberExpr
import de.jeanlucmakiola.clockula.domain.repeat.RepeatCondition
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.theme.RepeatBlockColors
import kotlin.math.min

internal data class ScratchBlockPalette(
    val fill: Color,
    val border: Color,
)

internal enum class ScratchBlockKind {
    HAT,
    STACK,
    BOOLEAN,
    REPORTER,
    C_BLOCK,
    E_BLOCK,
}

/** 还原 Scratch 3.0 六大标志性几何轮廓。 */
internal object ScratchShapes {

    /** 事件帽型积木：顶部圆弧拱帽 + 底部拼图凸槽。 */
    val Hat: Shape = object : Shape {
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
            val w = size.width
            val h = size.height
            val r = with(density) { 4.dp.toPx() }
            val hatArchH = with(density) { 12.dp.toPx() }.coerceAtMost(h * 0.36f)
            val notchOffset = with(density) { 14.dp.toPx() }
            val notchW = with(density) { 26.dp.toPx() }.coerceAtMost(w * 0.35f)
            val notchH = with(density) { 4.dp.toPx() }.coerceAtMost(h * 0.14f)
            val bodyBottom = h - notchH
            val p = Path().apply {
                moveTo(0f, hatArchH)
                quadraticTo(min(w * 0.24f, with(density) { 64.dp.toPx() }), -hatArchH * 0.35f, min(w * 0.48f, with(density) { 128.dp.toPx() }), hatArchH)
                lineTo(w - r, hatArchH)
                quadraticTo(w, hatArchH, w, hatArchH + r)
                lineTo(w, bodyBottom - r)
                quadraticTo(w, bodyBottom, w - r, bodyBottom)
                lineTo(notchOffset + notchW, bodyBottom)
                lineTo(notchOffset + notchW - notchH, h)
                lineTo(notchOffset + notchH, h)
                lineTo(notchOffset, bodyBottom)
                lineTo(r, bodyBottom)
                quadraticTo(0f, bodyBottom, 0f, bodyBottom - r)
                close()
            }
            return Outline.Generic(p)
        }
    }

    /** 动作拼图积木：顶部凹槽 + 底部凸槽。 */
    val Stack: Shape = object : Shape {
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
            val w = size.width
            val h = size.height
            val r = with(density) { 4.dp.toPx() }
            val notchOffset = with(density) { 14.dp.toPx() }
            val notchW = with(density) { 24.dp.toPx() }.coerceAtMost(w * 0.35f)
            val notchH = with(density) { 4.dp.toPx() }.coerceAtMost(h * 0.14f)
            val bodyBottom = h - notchH
            val p = Path().apply {
                moveTo(r, 0f)
                lineTo(notchOffset, 0f)
                lineTo(notchOffset + notchH, notchH)
                lineTo(notchOffset + notchW - notchH, notchH)
                lineTo(notchOffset + notchW, 0f)
                lineTo(w - r, 0f)
                quadraticTo(w, 0f, w, r)
                lineTo(w, bodyBottom - r)
                quadraticTo(w, bodyBottom, w - r, bodyBottom)
                lineTo(notchOffset + notchW, bodyBottom)
                lineTo(notchOffset + notchW - notchH, h)
                lineTo(notchOffset + notchH, h)
                lineTo(notchOffset, bodyBottom)
                lineTo(r, bodyBottom)
                quadraticTo(0f, bodyBottom, 0f, bodyBottom - r)
                lineTo(0f, r)
                quadraticTo(0f, 0f, r, 0f)
                close()
            }
            return Outline.Generic(p)
        }
    }

    /** 布尔条件积木：经典尖头六边形 `< ... >`。 */
    val BooleanHex: Shape = object : Shape {
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
            val w = size.width
            val h = size.height
            val tip = (h * 0.48f).coerceAtMost(w * 0.28f)
            val p = Path().apply {
                moveTo(tip, 0f)
                lineTo(w - tip, 0f)
                lineTo(w, h / 2f)
                lineTo(w - tip, h)
                lineTo(tip, h)
                lineTo(0f, h / 2f)
                close()
            }
            return Outline.Generic(p)
        }
    }

    /** 数值/表达式积木：圆角胶囊 `( ... )`。 */
    val ReporterPill: Shape = object : Shape {
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
            val radius = size.height / 2f
            return Outline.Rounded(
                androidx.compose.ui.geometry.RoundRect(
                    left = 0f,
                    top = 0f,
                    right = size.width,
                    bottom = size.height,
                    cornerRadius = CornerRadius(radius, radius),
                ),
            )
        }
    }
}

internal fun paletteOf(condition: RepeatCondition, colors: RepeatBlockColors): ScratchBlockPalette = when (condition) {
    is RepeatCondition.AllOf,
    is RepeatCondition.AnyOf,
    is RepeatCondition.Xor,
    is RepeatCondition.AtLeastN,
    is RepeatCondition.Not,
    is RepeatCondition.IfThenElse,
    -> ScratchBlockPalette(colors.logicContainer, colors.logicBorder)
    is RepeatCondition.DaysOfWeek,
    is RepeatCondition.EveryNWeeks,
    is RepeatCondition.WeekParity,
    -> ScratchBlockPalette(colors.weekdayContainer, colors.weekdayBorder)
    is RepeatCondition.HolidayState,
    is RepeatCondition.WorkdayStreakMatch,
    is RepeatCondition.WorkdayPositionInPeriod,
    is RepeatCondition.WorkdayWithWeekday,
    -> ScratchBlockPalette(colors.holidayContainer, colors.holidayBorder)
    is RepeatCondition.DateOffset,
    is RepeatCondition.QuarterOfYear,
    RepeatCondition.LeapYear,
    is RepeatCondition.DayOfYearRange,
    is RepeatCondition.MonthDaysFromEnd,
    is RepeatCondition.YearlyDate,
    is RepeatCondition.EveryNDays,
    is RepeatCondition.EveryNMonths,
    is RepeatCondition.DaysOfMonth,
    is RepeatCondition.NthWeekdayOfMonth,
    is RepeatCondition.ExactDates,
    is RepeatCondition.DateRange,
    is RepeatCondition.MonthsOfYear,
    -> ScratchBlockPalette(colors.calendarContainer, colors.calendarBorder)
    is RepeatCondition.LunarDateMatch,
    is RepeatCondition.LunarSpecialDay,
    is RepeatCondition.SolarTermMatch,
    is RepeatCondition.SolarTermOffset,
    -> ScratchBlockPalette(colors.lunarContainer, colors.lunarBorder)
    is RepeatCondition.CompareNumbers -> ScratchBlockPalette(colors.operatorsFill, colors.operatorsBorder)
    is RepeatCondition.VarBoolRead -> ScratchBlockPalette(colors.variablesFill, colors.variablesBorder)
    is RepeatCondition.AlarmTimeCompare,
    is RepeatCondition.AlarmLabelMatch,
    is RepeatCondition.AlarmKindMatch,
    is RepeatCondition.AlarmIdMatch,
    -> ScratchBlockPalette(colors.actionsFill, colors.actionsBorder)
}

internal fun paletteOf(expr: NumberExpr, colors: RepeatBlockColors): ScratchBlockPalette = when (expr) {
    is NumberExpr.Literal,
    is NumberExpr.BinaryOp,
    is NumberExpr.Abs,
    -> ScratchBlockPalette(colors.operatorsFill, colors.operatorsBorder)
    is NumberExpr.DateMetric -> ScratchBlockPalette(colors.calendarContainer, colors.calendarBorder)
    is NumberExpr.VarNumberRead -> ScratchBlockPalette(colors.variablesFill, colors.variablesBorder)
    is NumberExpr.IfElseNumber -> ScratchBlockPalette(colors.logicContainer, colors.logicBorder)
}

internal fun paletteOf(stmt: GlobalStatement, colors: RepeatBlockColors): ScratchBlockPalette = when (stmt) {
    is GlobalStatement.SetBoolVar,
    is GlobalStatement.SetNumberVar,
    is GlobalStatement.ChangeNumberVar,
    -> ScratchBlockPalette(colors.variablesFill, colors.variablesBorder)
    is GlobalStatement.IfThenElse -> ScratchBlockPalette(colors.logicContainer, colors.logicBorder)
    is GlobalStatement.Action -> paletteOf(stmt.effect, colors)
}

internal fun paletteOf(action: GlobalAction, colors: RepeatBlockColors): ScratchBlockPalette = when (action) {
    GlobalAction.StopMatching -> ScratchBlockPalette(colors.logicContainer, colors.logicBorder)
    else -> ScratchBlockPalette(colors.actionsFill, colors.actionsBorder)
}

/** 绘制 Scratch 3.0 标志性事件帽型积木。 */
@Composable
internal fun ScratchHatBlock(
    title: String,
    fill: Color,
    border: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(ScratchShapes.Hat)
            .background(fill, ScratchShapes.Hat)
            .border(1.25.dp, border, ScratchShapes.Hat)
            .padding(start = 14.dp, end = 10.dp, top = 16.dp, bottom = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AdaptiveText(
                text = title,
                color = textColor,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            trailing()
        }
    }
}

/** 绘制 Scratch 3.0 尖头六边形布尔条件积木 `< ... >`。 */
@Composable
internal fun ScratchBooleanBlock(
    palette: ScratchBlockPalette,
    textColor: Color,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    highlightColor: Color = palette.border,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier = modifier
            .clip(ScratchShapes.BooleanHex)
            .background(palette.fill, ScratchShapes.BooleanHex)
            .border(
                width = if (highlighted) 2.25.dp else 1.25.dp,
                color = if (highlighted) highlightColor else palette.border,
                shape = ScratchShapes.BooleanHex,
            )
            .then(clickMod)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

/** 绘制 Scratch 3.0 圆角胶囊数值/表达式积木 `( ... )`。 */
@Composable
internal fun ScratchReporterBlock(
    palette: ScratchBlockPalette,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier = modifier
            .clip(ScratchShapes.ReporterPill)
            .background(palette.fill, ScratchShapes.ReporterPill)
            .border(1.1.dp, palette.border, ScratchShapes.ReporterPill)
            .then(clickMod)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

/** 绘制 Scratch 3.0 拼图凸凹槽动作积木。 */
@Composable
internal fun ScratchStackBlock(
    palette: ScratchBlockPalette,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    highlightColor: Color = palette.border,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(ScratchShapes.Stack)
            .background(palette.fill, ScratchShapes.Stack)
            .border(
                width = if (highlighted) 2.25.dp else 1.25.dp,
                color = if (highlighted) highlightColor else palette.border,
                shape = ScratchShapes.Stack,
            )
            .then(clickMod)
            .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

/** 绘制 Scratch 3.0 C 型 / E 型控制逻辑积木外壳（顶栏 + 左侧脊柱 + 凹槽 + 可选「否则」隔梁 + 底托）。 */
@Composable
internal fun ScratchCBlock(
    palette: ScratchBlockPalette,
    textColor: Color,
    isTarget: Boolean,
    snapHighlight: Color,
    header: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    middleLabel: String? = null,
    onHeaderClick: (() -> Unit)? = null,
    thenContent: @Composable () -> Unit,
    elseContent: (@Composable () -> Unit)? = null,
) {
    val strokeColor = if (isTarget) snapHighlight else palette.border
    val strokeWidth = if (isTarget) 2.5.dp else 1.25.dp
    val clickMod = if (onHeaderClick != null) Modifier.clickable(onClick = onHeaderClick) else Modifier
    val corner = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomEnd = 6.dp)
    val bottomShape = RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp, topEnd = 6.dp)

    Column(modifier = modifier.fillMaxWidth()) {
        // 顶栏（含可选六边形内嵌条件槽与快捷按钮）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(corner)
                .background(palette.fill, corner)
                .border(strokeWidth, strokeColor, corner)
                .then(clickMod)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            content = header,
        )

        // 第一凹槽（C 臂左侧脊柱 + 缩进内容）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(16.dp)
                    .fillMaxHeight()
                    .background(palette.fill)
                    .border(width = strokeWidth, color = strokeColor),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 6.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                thenContent()
            }
        }

        // E 型积木的中间「否则」隔梁与第二凹槽
        if (elseContent != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.fill)
                    .border(strokeWidth, strokeColor)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AdaptiveText(
                    text = middleLabel.orEmpty(),
                    color = textColor,
                    fontWeight = FontWeight.Bold,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
            ) {
                Box(
                    modifier = Modifier
                        .width(16.dp)
                        .fillMaxHeight()
                        .background(palette.fill)
                        .border(width = strokeWidth, color = strokeColor),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 6.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    elseContent()
                }
            }
        }

        // 底部脚托（Scratch 标志性 C 脚与小凸槽指示）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(bottomShape)
                .background(palette.fill, bottomShape)
                .border(strokeWidth, strokeColor, bottomShape),
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(14.dp)) {
                drawLine(
                    color = strokeColor.copy(alpha = 0.45f),
                    start = Offset(22.dp.toPx(), size.height * 0.5f),
                    end = Offset(46.dp.toPx(), size.height * 0.5f),
                    strokeWidth = 2.dp.toPx(),
                )
            }
        }
    }
}

/** 积木内部凹陷参数槽（如数字/枚举/变量标签）。 */
@Composable
internal fun ScratchSlotPill(
    text: String,
    colors: RepeatBlockColors,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Box(
        modifier = modifier
            .clip(ScratchShapes.ReporterPill)
            .background(colors.slotFill, ScratchShapes.ReporterPill)
            .border(0.9.dp, colors.slotStroke, ScratchShapes.ReporterPill)
            .then(clickMod)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        AdaptiveText(
            text = text,
            color = colors.onBlockText,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/** 2D 自由画布点阵背景绘制。 */
@Composable
internal fun ScratchDotGrid(
    colors: RepeatBlockColors,
    pan: Offset,
    scale: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.background(colors.canvasBackground)) {
        val spacing = (24.dp.toPx() * scale).coerceAtLeast(12f)
        val offsetX = ((pan.x % spacing) + spacing) % spacing
        val offsetY = ((pan.y % spacing) + spacing) % spacing
        val dotRadius = (1.5.dp.toPx() * scale).coerceIn(1f, 3.5f)
        var x = offsetX
        while (x < size.width) {
            var y = offsetY
            while (y < size.height) {
                drawCircle(
                    color = colors.canvasGridDot,
                    radius = dotRadius,
                    center = Offset(x, y),
                )
                y += spacing
            }
            x += spacing
        }
    }
}

/** 小型积木几何图例徽标，用于三模式或分类芯片前缀。 */
@Composable
internal fun ScratchCategoryDot(color: Color, border: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.width(12.dp).height(12.dp)) {
        drawCircle(color = color, radius = size.minDimension / 2f)
        drawCircle(
            color = border,
            radius = size.minDimension / 2f,
            style = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round),
        )
    }
}

/** 在沙盒跟踪模式中渲染积木结果角标（真 / 假 / 跳过）。 */
@Composable
internal fun TraceResultBadge(
    boolResult: Boolean?,
    numberResult: Int?,
    skipped: Boolean,
    colors: RepeatBlockColors,
    passLabel: String,
    failLabel: String,
    skipLabel: String,
) {
    val (bg, text) = when {
        skipped -> colors.traceFailBg.copy(alpha = 0.6f) to skipLabel
        numberResult != null -> colors.operatorsFill to "= $numberResult"
        boolResult == true -> colors.tracePassBg to passLabel
        boolResult == false -> colors.traceFailBg to failLabel
        else -> return
    }
    Box(
        modifier = Modifier
            .clip(ScratchShapes.ReporterPill)
            .background(bg, ScratchShapes.ReporterPill)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        AdaptiveText(
            text = text,
            color = colors.onBlockText,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}
