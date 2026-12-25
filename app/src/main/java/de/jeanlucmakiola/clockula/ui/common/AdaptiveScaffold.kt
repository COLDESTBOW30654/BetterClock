package de.jeanlucmakiola.clockula.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalAppBackdrop
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalLiquidGlass
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar as MiuixSmallTopAppBar
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 自适应主标签页壳层：
 * - `Miuix` 模式使用原生大标题可折叠 `TopAppBar` + `MiuixScrollBehavior`，
 *   并将 `layerBackdrop(tabBackdrop)` 放在滚动容器**外层**（屏幕尺寸视口），避免长列表采样偏移或纹理超限；
 *   顶栏与 FAB 作为兄弟节点在 `tabBackdrop` 外采样，绝不触发自采样循环。
 * - `MD3` 模式沿用 `floret-kit` 的 `CollapsingScaffold`。
 */
@Composable
internal fun AdaptiveTabScaffold(
    title: String,
    modifier: Modifier = Modifier,
    scrollable: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable ColumnScope.(topContentPadding: Dp) -> Unit,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        val scrollBehavior = MiuixScrollBehavior(rememberTopAppBarState())
        val glass = LocalLiquidGlass.current
        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val largeTopInset = statusTop + MiuixTabTopBarHeight
        val tabBackdrop = rememberLayerBackdrop()
        val topBarColor = if (glass) {
            MiuixTheme.colorScheme.background.copy(alpha = 0.72f)
        } else {
            MiuixTheme.colorScheme.background
        }
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MiuixTheme.colorScheme.background)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
        ) {
            // 先包裹屏幕尺寸的 layerBackdrop，再挂载 verticalScroll，确保 Backdrop 始终是视口大小。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .layerBackdrop(tabBackdrop),
            ) {
                val columnModifier = Modifier
                    .fillMaxSize()
                    .let { if (scrollable) it.verticalScroll(rememberScrollState()) else it }
                Column(modifier = columnModifier) {
                    CompositionLocalProvider(LocalAppBackdrop provides null) {
                        content(largeTopInset)
                    }
                }
            }

            CompositionLocalProvider(LocalAppBackdrop provides tabBackdrop) {
                MiuixTopAppBar(
                    title = title,
                    largeTitle = title,
                    color = topBarColor,
                    titleColor = MiuixTheme.colorScheme.onBackground,
                    largeTitleColor = MiuixTheme.colorScheme.onBackground,
                    actions = actions,
                    scrollBehavior = scrollBehavior,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
                            ),
                        )
                        .padding(end = 16.dp, bottom = 16.dp),
                ) {
                    floatingActionButton()
                }
            }
        }
    } else {
        CollapsingScaffold(
            title = title,
            modifier = modifier,
            scrollable = scrollable,
            actions = actions,
            floatingActionButton = floatingActionButton,
        ) {
            content(0.dp)
        }
    }
}

/**
 * 自适应二级页面壳层（替代 `floret-kit` 的 `CollapsingScaffold`）：
 * - `Miuix` 模式使用原生 `Scaffold` + `SmallTopAppBar` + `AppIcons.arrowBack()` + 预测性返回。
 * - `MD3` 模式沿用 `CollapsingScaffold`。
 */
@Composable
internal fun AdaptiveSubScaffold(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    scrollable: Boolean = true,
    predictiveBack: Boolean = false,
    visible: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(bottom = 24.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        val scrollBehavior = MiuixScrollBehavior(rememberTopAppBarState())
        val backMod = if (predictiveBack && onBack != null) {
            modifier.appPredictiveBack(onBack = onBack, enabled = visible, visible = visible)
        } else {
            modifier
        }
        MiuixScaffold(
            modifier = backMod
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = MiuixTheme.colorScheme.background,
            topBar = {
                MiuixSmallTopAppBar(
                    title = title,
                    color = MiuixTheme.colorScheme.background,
                    titleColor = MiuixTheme.colorScheme.onBackground,
                    navigationIcon = {
                        if (onBack != null) {
                            MiuixIconButton(
                                onClick = onBack,
                                modifier = Modifier.padding(start = 12.dp),
                            ) {
                                MiuixIcon(
                                    imageVector = AppIcons.arrowBack(),
                                    contentDescription = stringResource(R.string.settings_back),
                                    tint = MiuixTheme.colorScheme.onBackground,
                                )
                            }
                        }
                    },
                    actions = actions,
                    scrollBehavior = scrollBehavior,
                )
            },
            bottomBar = bottomBar ?: {},
            floatingActionButton = floatingActionButton,
        ) { paddingValues ->
            val colMod = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .let { if (scrollable) it.verticalScroll(rememberScrollState()) else it }
                .padding(contentPadding)
            Column(modifier = colMod) {
                content()
                if (scrollable) {
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    } else {
        if (bottomBar == null) {
            CollapsingScaffold(
                title = title,
                modifier = modifier,
                onBack = onBack,
                scrollable = scrollable,
                predictiveBack = predictiveBack,
                visible = visible,
                actions = actions,
                floatingActionButton = floatingActionButton,
                content = content,
            )
        } else {
            Column(modifier = modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f)) {
                    CollapsingScaffold(
                        title = title,
                        onBack = onBack,
                        scrollable = scrollable,
                        predictiveBack = predictiveBack,
                        visible = visible,
                        actions = actions,
                        floatingActionButton = floatingActionButton,
                        content = content,
                    )
                }
                bottomBar()
            }
        }
    }
}

private val MiuixTabTopBarHeight = 112.dp
