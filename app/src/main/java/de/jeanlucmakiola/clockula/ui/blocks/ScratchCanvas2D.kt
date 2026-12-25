package de.jeanlucmakiola.clockula.ui.blocks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIcon
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.theme.LocalRepeatBlockColors
import kotlin.math.hypot
import kotlin.math.roundToInt

/** 2D 自由画布中的可渲染 Scratch 节点快照（从同一不可变 AST 投影，切换模式零丢失）。 */
internal data class CanvasBlockNode(
    val key: String,
    val label: String,
    val kind: ScratchBlockKind,
    val palette: ScratchBlockPalette,
    val isContainer: Boolean,
    val isSelected: Boolean,
    val depth: Int,
    val defaultPos: Offset,
    val canDelete: Boolean,
    val onTap: () -> Unit,
    val onDelete: () -> Unit,
    val onSnapInto: ((targetKey: String) -> Unit)? = null,
)

/**
 * 自由 2D 无限画布（支持双指缩放 0.5x–1.8x、单指平移背景、拖放磁吸目标光环、角落垃圾桶删除、
 * 一键自动整理排版与适应屏幕）。
 *
 * 与自动排版树、混合表达式视图共享同一不可变 AST，仅坐标临时存于画布会话内。
 */
@Composable
internal fun ScratchCanvas2D(
    nodes: List<CanvasBlockNode>,
    onSnapNode: (sourceKey: String, targetKey: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRepeatBlockColors.current
    var pan by remember { mutableStateOf(Offset(24f, 24f)) }
    var scale by remember { mutableFloatStateOf(1f) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val positions = remember { mutableStateMapOf<String, Offset>() }
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var snapTargetKey by remember { mutableStateOf<String?>(null) }
    var overTrash by remember { mutableStateOf(false) }

    // 同步新增/删除节点，默认使用从 AST 自动排版生成的坐标。
    LaunchedEffect(nodes) {
        val validKeys = nodes.map { it.key }.toSet()
        positions.keys.filter { it !in validKeys }.forEach { positions.remove(it) }
        nodes.forEach { n ->
            if (n.key !in positions) positions[n.key] = n.defaultPos
        }
    }

    val autoArrange = {
        nodes.forEach { n -> positions[n.key] = n.defaultPos }
        pan = Offset(24f, 24f)
        scale = 1f
    }

    val fitScreen = {
        if (nodes.isNotEmpty() && viewport.width > 0 && viewport.height > 0) {
            val minX = nodes.minOf { (positions[it.key] ?: it.defaultPos).x }
            val minY = nodes.minOf { (positions[it.key] ?: it.defaultPos).y }
            val maxX = nodes.maxOf { (positions[it.key] ?: it.defaultPos).x + 280f }
            val maxY = nodes.maxOf { (positions[it.key] ?: it.defaultPos).y + 84f }
            val sx = viewport.width / (maxX - minX + 48f).coerceAtLeast(1f)
            val sy = viewport.height / (maxY - minY + 48f).coerceAtLeast(1f)
            scale = minOf(sx, sy).coerceIn(0.5f, 1.25f)
            pan = Offset(24f - minX * scale, 24f - minY * scale)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(420.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, colors.canvasGridDot, RoundedCornerShape(16.dp))
            .onSizeChanged { viewport = it }
            .pointerInput(Unit) {
                detectTransformGestures { _, gesturePan, gestureZoom, _ ->
                    val nextScale = (scale * gestureZoom).coerceIn(0.5f, 1.8f)
                    scale = nextScale
                    pan += gesturePan
                }
            },
    ) {
        ScratchDotGrid(
            colors = colors,
            pan = pan,
            scale = scale,
            modifier = Modifier.fillMaxSize(),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = pan.x
                    translationY = pan.y
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            nodes.forEach { node ->
                val pos = positions[node.key] ?: node.defaultPos
                val isDragging = draggingKey == node.key
                val isSnapTarget = snapTargetKey == node.key
                val shape = when (node.kind) {
                    ScratchBlockKind.HAT -> ScratchShapes.Hat
                    ScratchBlockKind.BOOLEAN -> ScratchShapes.BooleanHex
                    ScratchBlockKind.REPORTER -> ScratchShapes.ReporterPill
                    ScratchBlockKind.STACK,
                    ScratchBlockKind.C_BLOCK,
                    ScratchBlockKind.E_BLOCK,
                    -> ScratchShapes.Stack
                }
                val borderColor = when {
                    isSnapTarget -> colors.snapHighlight
                    node.isSelected -> colors.snapHighlight
                    else -> node.palette.border
                }
                val borderWidth = if (isSnapTarget || node.isSelected) 2.5.dp else 1.25.dp

                Box(
                    modifier = Modifier
                        .zIndex(if (isDragging) 10f else node.depth.toFloat())
                        .offset { IntOffset(pos.x.roundToInt(), pos.y.roundToInt()) }
                        .widthIn(min = 120.dp, max = 300.dp)
                        .clip(shape)
                        .background(node.palette.fill, shape)
                        .border(borderWidth, borderColor, shape)
                        .clickable { node.onTap() }
                        .pointerInput(node.key, nodes) {
                            detectDragGestures(
                                onDragStart = {
                                    draggingKey = node.key
                                    snapTargetKey = null
                                    overTrash = false
                                },
                                onDragEnd = {
                                    val target = snapTargetKey
                                    val deleting = overTrash && node.canDelete
                                    draggingKey = null
                                    snapTargetKey = null
                                    overTrash = false
                                    if (deleting) {
                                        node.onDelete()
                                    } else if (target != null && target != node.key) {
                                        onSnapNode(node.key, target)
                                    }
                                },
                                onDragCancel = {
                                    draggingKey = null
                                    snapTargetKey = null
                                    overTrash = false
                                },
                            ) { change, dragAmount ->
                                change.consume()
                                val current = (positions[node.key] ?: node.defaultPos) + dragAmount
                                positions[node.key] = current
                                val screenX = current.x * scale + pan.x
                                val screenY = current.y * scale + pan.y
                                overTrash = node.canDelete &&
                                    viewport.width > 0 &&
                                    screenX > viewport.width - 140f &&
                                    screenY > viewport.height - 140f
                                snapTargetKey = nodes
                                    .filter { it.isContainer && it.key != node.key }
                                    .minByOrNull { target ->
                                        val tp = positions[target.key] ?: target.defaultPos
                                        hypot((current.x - tp.x).toDouble(), (current.y - tp.y).toDouble())
                                    }
                                    ?.takeIf { target ->
                                        val tp = positions[target.key] ?: target.defaultPos
                                        hypot((current.x - tp.x).toDouble(), (current.y - tp.y).toDouble()) < 110.0
                                    }
                                    ?.key
                            }
                        }
                        .padding(
                            horizontal = if (node.kind == ScratchBlockKind.BOOLEAN) 18.dp else 14.dp,
                            vertical = if (node.kind == ScratchBlockKind.HAT) 14.dp else 9.dp,
                        ),
                ) {
                    AdaptiveText(
                        text = node.label,
                        color = colors.onBlockText,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                    )
                }
            }
        }

        // 右上角画布操作工具条：自动整理 / 适应屏幕
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.logicContainer.copy(alpha = 0.92f))
                    .clickable(onClick = autoArrange)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                AdaptiveText(
                    text = stringResource(R.string.block_canvas_auto_arrange),
                    color = colors.onBlockText,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.weekdayContainer.copy(alpha = 0.92f))
                    .clickable(onClick = fitScreen)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                AdaptiveText(
                    text = stringResource(R.string.block_canvas_fit),
                    color = colors.onBlockText,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // 右下角拖放垃圾桶（拖拽可删节点时高亮）
        if (draggingKey != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(if (overTrash) colors.lunarContainer else colors.traceFailBg.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center,
            ) {
                AdaptiveIcon(
                    imageVector = AppIcons.delete(),
                    contentDescription = stringResource(R.string.block_editor_delete_block),
                    tint = colors.onBlockText,
                )
            }
        }

        // 左下角缩放倍率提示
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.traceFailBg.copy(alpha = 0.72f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            AdaptiveText(
                text = "${(scale * 100).roundToInt()}%",
                color = colors.onBlockText,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
