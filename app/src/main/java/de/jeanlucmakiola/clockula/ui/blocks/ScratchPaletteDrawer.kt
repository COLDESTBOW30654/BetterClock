package de.jeanlucmakiola.clockula.ui.blocks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.theme.LocalRepeatBlockColors

internal data class ScratchPaletteCategorySpec<C>(
    val id: C,
    val label: String,
    val dotColor: Color,
    val dotBorder: Color,
)

internal data class ScratchPaletteBlockSpec<T>(
    val label: String,
    val kind: ScratchBlockKind,
    val fill: Color,
    val border: Color,
    val payload: T,
)

/**
 * 经典 Scratch 3.0 分类积木抽屉：
 * - 顶部横向彩色圆点分类条；
 * - 下方按真实积木几何轮廓（六边形布尔 / 胶囊数值 / 凸凹动作 / C 型逻辑）渲染可点按插入的积木块。
 */
@Composable
internal fun <C, T> ScratchPaletteDrawer(
    categories: List<ScratchPaletteCategorySpec<C>>,
    selectedCategory: C,
    onSelectCategory: (C) -> Unit,
    blocks: List<ScratchPaletteBlockSpec<T>>,
    onPickBlock: (T) -> Unit,
    containerColor: Color,
    textColor: Color,
    selectedBgColor: Color,
    modifier: Modifier = Modifier,
) {
    val blockColors = LocalRepeatBlockColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(containerColor)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
            )
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            categories.forEach { cat ->
                val selected = cat.id == selectedCategory
                val shape = RoundedCornerShape(16.dp)
                Row(
                    modifier = Modifier
                        .clip(shape)
                        .background(if (selected) selectedBgColor else Color.Transparent, shape)
                        .border(
                            width = if (selected) 1.5.dp else 0.75.dp,
                            color = if (selected) cat.dotColor else cat.dotBorder.copy(alpha = 0.35f),
                            shape = shape,
                        )
                        .clickable { onSelectCategory(cat.id) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ScratchCategoryDot(color = cat.dotColor, border = cat.dotBorder)
                    AdaptiveText(
                        text = cat.label,
                        color = textColor,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            blocks.forEach { block ->
                val blockShape = when (block.kind) {
                    ScratchBlockKind.BOOLEAN -> ScratchShapes.BooleanHex
                    ScratchBlockKind.REPORTER -> ScratchShapes.ReporterPill
                    ScratchBlockKind.HAT -> ScratchShapes.Hat
                    ScratchBlockKind.STACK,
                    ScratchBlockKind.C_BLOCK,
                    ScratchBlockKind.E_BLOCK,
                    -> ScratchShapes.Stack
                }
                val padH = if (block.kind == ScratchBlockKind.BOOLEAN) 16.dp else 12.dp
                Row(
                    modifier = Modifier
                        .clip(blockShape)
                        .background(block.fill, blockShape)
                        .border(1.2.dp, block.border, blockShape)
                        .clickable { onPickBlock(block.payload) }
                        .padding(horizontal = padH, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AdaptiveText(
                        text = "+ " + block.label,
                        color = blockColors.onBlockText,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
