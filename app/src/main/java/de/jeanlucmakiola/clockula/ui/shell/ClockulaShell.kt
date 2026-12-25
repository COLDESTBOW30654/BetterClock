package de.jeanlucmakiola.clockula.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.alarms.AlarmEditorScreen
import de.jeanlucmakiola.clockula.ui.alarms.AlarmRoutes
import de.jeanlucmakiola.clockula.ui.alarms.AlarmsScreen
import de.jeanlucmakiola.clockula.ui.bedtime.BedtimeScreen
import de.jeanlucmakiola.clockula.ui.common.appPredictiveBack
import de.jeanlucmakiola.clockula.ui.common.predictivePopEnter
import de.jeanlucmakiola.clockula.ui.common.predictivePopExit
import de.jeanlucmakiola.clockula.ui.common.predictivePushEnter
import de.jeanlucmakiola.clockula.ui.common.predictivePushExit
import de.jeanlucmakiola.clockula.ui.settings.BackupScreen
import de.jeanlucmakiola.clockula.ui.settings.GlobalAlarmRulesScreen
import de.jeanlucmakiola.clockula.ui.settings.LegalDocumentKind
import de.jeanlucmakiola.clockula.ui.settings.LegalDocumentScreen
import de.jeanlucmakiola.clockula.ui.settings.SelfCheckScreen
import de.jeanlucmakiola.clockula.ui.settings.SettingsRoutes
import de.jeanlucmakiola.clockula.ui.settings.SettingsScreen
import de.jeanlucmakiola.clockula.ui.stopwatch.StopwatchScreen
import de.jeanlucmakiola.clockula.ui.theme.LocalAppBackdrop
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.timers.TimerEditorScreen
import de.jeanlucmakiola.clockula.ui.timers.TimerRoutes
import de.jeanlucmakiola.clockula.ui.timers.TimerSetupScreen
import de.jeanlucmakiola.clockula.ui.timers.TimersScreen
import de.jeanlucmakiola.clockula.ui.worldclock.WorldClockScreen
import de.jeanlucmakiola.floret.identity.rememberReduceMotion
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.sign

/**
 * 5 栏自适应主壳层：闹钟 / 计时器 / 秒表 / 世界时钟 / 设置。
 * - `MD3` 模式沿用 `NavigationSuiteScaffold`。
 * - `Miuix` 手机模式使用胶囊悬浮底部导航栏（`MiuixFloatingNavBar`），
 *   内容区包裹于 `layerBackdrop`（不含底栏、胶囊、FAB 自身，防止自采样），
 *   宽屏/平板保留侧栏布局。
 */
@Composable
fun ClockulaShell(
    modifier: Modifier = Modifier,
    pureBlack: Boolean = false,
    openRequest: ShellRequest? = null,
    onRequestConsumed: () -> Unit = {},
    viewModel: ShellViewModel = hiltViewModel(),
    navController: NavHostController = rememberNavController(),
) {
    val pill by viewModel.livePill.collectAsStateWithLifecycle()
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReduceMotion()
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX

    val pagerState = rememberPagerState(initialPage = ShellNavigation.pageOf(ShellNavigation.start)) {
        ShellNavigation.topLevel.size
    }
    var tabInFlight by remember { mutableStateOf<ClockulaDestination?>(null) }
    val selected = tabInFlight ?: ShellNavigation.destinationAt(pagerState.targetPage)
    var settingsSectionOpen by rememberSaveable { mutableStateOf(false) }
    val back = ShellNavigation.onBack(route, selected)

    val navigationSuiteType = NavigationSuiteScaffoldDefaults.navigationSuiteType(currentWindowAdaptiveInfoV2())
    val useFloatingMiuixBar = isMiuix && ShellNavigation.swipesBetweenTabs(navigationSuiteType)
    var dismissCandidates by rememberSaveable { mutableStateOf(LongArray(0)) }

    fun select(selection: TabSelection) {
        if (selection.popToTabs) navController.popBackStack(ShellNavigation.TABS_ROUTE, inclusive = false)
        val page = ShellNavigation.pageOf(selection.destination)
        if (!selection.animate || reduceMotion) {
            pagerState.requestScrollToPage(page)
            return
        }
        scope.launch {
            tabInFlight = selection.destination
            try {
                pagerState.slideTo(page)
            } finally {
                tabInFlight = null
            }
        }
    }

    LaunchedEffect(openRequest) {
        when (val request = openRequest) {
            null -> return@LaunchedEffect
            is ShellRequest.OpenTab -> select(ShellNavigation.onTabRequested(route, request.destination))
            is ShellRequest.OpenAlarmEditor -> {
                select(ShellNavigation.onTabRequested(route, ClockulaDestination.ALARMS))
                navController.navigate(AlarmRoutes.editor(request.alarmId))
            }
            ShellRequest.ComposeTimer -> {
                select(ShellNavigation.onTabRequested(route, ClockulaDestination.TIMERS))
                navController.navigate(TimerRoutes.NEW)
            }
            is ShellRequest.ChooseAlarmToDismiss -> {
                select(ShellNavigation.onTabRequested(route, ClockulaDestination.ALARMS))
                dismissCandidates = request.alarmIds.toLongArray()
            }
            ShellRequest.OpenBedtime -> {
                select(ShellNavigation.onTabRequested(route, selected))
                navController.navigate(SettingsRoutes.BEDTIME)
            }
        }
        onRequestConsumed()
    }

    // 处于「设置」标签页内的子页面时，禁用 Pager 横滑以防与侧滑返回冲突。
    val pagerScrollEnabled = ShellNavigation.swipesBetweenTabs(navigationSuiteType) &&
        !(selected == ClockulaDestination.SETTINGS && settingsSectionOpen)

    val tabBackEnabled = back is ShellBackAction.GoTo &&
        !(selected == ClockulaDestination.SETTINGS && settingsSectionOpen)
    val tabBackModifier = Modifier.appPredictiveBack(
        onBack = {
            if (back is ShellBackAction.GoTo) select(ShellNavigation.onTabSelected(route, back.destination))
        },
        enabled = tabBackEnabled,
        visible = true,
    )

    val hostContent: @Composable (Modifier) -> Unit = { contentModifier ->
        val extraBarInset = if (useFloatingMiuixBar) FloatingNavBarDefaults.TotalInset else 0.dp
        val pillBand = if (pill != null) ShellDefaults.LivePillBand else 0.dp
        CompositionLocalProvider(LocalLivePillInset provides (pillBand + extraBarInset)) {
            NavHost(
                navController = navController,
                startDestination = ShellNavigation.TABS_ROUTE,
                modifier = contentModifier,
                enterTransition = { predictivePushEnter(reduceMotion) },
                exitTransition = { predictivePushExit(reduceMotion) },
                popEnterTransition = { predictivePopEnter(reduceMotion) },
                popExitTransition = { predictivePopExit(reduceMotion) },
            ) {
                composable(ShellNavigation.TABS_ROUTE) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = tabBackModifier.fillMaxSize(),
                        key = { ShellNavigation.destinationAt(it).key },
                        userScrollEnabled = pagerScrollEnabled,
                    ) { page ->
                        Tab(
                            destination = ShellNavigation.destinationAt(page),
                            navController = navController,
                            dismissCandidates = dismissCandidates,
                            onDismissCandidatesConsumed = { dismissCandidates = LongArray(0) },
                            onSettingsSectionOpenChanged = { settingsSectionOpen = it },
                        )
                    }
                }
                composable(
                    route = AlarmRoutes.EDITOR_PATTERN,
                    arguments = listOf(
                        navArgument(AlarmRoutes.ARG_ALARM_ID) { type = NavType.LongType },
                        navArgument(AlarmRoutes.ARG_PICK_TIME) {
                            type = NavType.BoolType
                            defaultValue = false
                        },
                    ),
                ) { entry ->
                    val alarmId = entry.arguments?.getLong(AlarmRoutes.ARG_ALARM_ID) ?: 0L
                    AlarmEditorScreen(
                        onBack = { navController.popBackStack() },
                        onOpenRepeatMode = { navController.navigate(AlarmRoutes.repeatMode(alarmId)) },
                        onOpenBlockEditor = { navController.navigate(AlarmRoutes.repeatBlocks(alarmId)) },
                        onOpenGlobalRules = { navController.navigate(SettingsRoutes.GLOBAL_ALARM_RULES) },
                        openTimePicker = entry.arguments?.getBoolean(AlarmRoutes.ARG_PICK_TIME) == true,
                    )
                }
                composable(
                    route = AlarmRoutes.REPEAT_MODE_PATTERN,
                    arguments = listOf(
                        navArgument(AlarmRoutes.ARG_ALARM_ID) { type = NavType.LongType },
                    ),
                ) { entry ->
                    val alarmId = entry.arguments?.getLong(AlarmRoutes.ARG_ALARM_ID) ?: 0L
                    de.jeanlucmakiola.clockula.ui.alarms.RepeatModePickerScreen(
                        onBack = { navController.popBackStack() },
                        onOpenBlockEditor = { navController.navigate(AlarmRoutes.repeatBlocks(alarmId)) },
                        onOpenHolidays = { navController.navigate(SettingsRoutes.HOLIDAYS) },
                        onOpenGlobalRules = { navController.navigate(SettingsRoutes.GLOBAL_ALARM_RULES) },
                    )
                }
                composable(
                    route = AlarmRoutes.REPEAT_BLOCKS_PATTERN,
                    arguments = listOf(
                        navArgument(AlarmRoutes.ARG_ALARM_ID) { type = NavType.LongType },
                    ),
                ) {
                    de.jeanlucmakiola.clockula.ui.alarms.RepeatBlockEditorScreen(
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(
                    route = TimerRoutes.EDITOR_PATTERN,
                    arguments = listOf(
                        navArgument(TimerRoutes.ARG_TIMER_ID) { type = NavType.LongType },
                    ),
                ) {
                    TimerEditorScreen(onBack = { navController.popBackStack() })
                }
                composable(TimerRoutes.NEW) {
                    TimerSetupScreen(onBack = { navController.popBackStack() })
                }
                composable(SettingsRoutes.SELF_CHECK) {
                    SelfCheckScreen(onBack = { navController.popBackStack() })
                }
                composable(SettingsRoutes.BACKUP) {
                    BackupScreen(onBack = { navController.popBackStack() })
                }
                composable(SettingsRoutes.BEDTIME) {
                    BedtimeScreen(onBack = { navController.popBackStack() })
                }
                composable(SettingsRoutes.HOLIDAYS) {
                    de.jeanlucmakiola.clockula.ui.settings.HolidaySettingsScreen(
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(SettingsRoutes.GLOBAL_ALARM_RULES) {
                    GlobalAlarmRulesScreen(
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(SettingsRoutes.CHANGELOG) {
                    LegalDocumentScreen(
                        kind = LegalDocumentKind.CHANGELOG,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(SettingsRoutes.LICENSE) {
                    LegalDocumentScreen(
                        kind = LegalDocumentKind.LICENSE,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(SettingsRoutes.PRIVACY) {
                    LegalDocumentScreen(
                        kind = LegalDocumentKind.PRIVACY,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }
    }

    if (useFloatingMiuixBar) {
        val backdrop = rememberLayerBackdrop()
        val hideBar = ShellNavigation.isNested(route)
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MiuixTheme.colorScheme.background),
        ) {
            // 被采样的背景内容层：向内部明确提供 null backdrop，防止任何子组件循环自采样崩溃。
            CompositionLocalProvider(LocalAppBackdrop provides null) {
                hostContent(
                    Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop),
                )
            }

            val bottomBarSpace = if (hideBar) 0.dp else FloatingNavBarDefaults.TotalInset
            LivePill(
                state = pill,
                onPrimaryAction = viewModel::onPillPrimaryAction,
                onStop = viewModel::onPillStop,
                backdrop = backdrop,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
                        ),
                    )
                    .padding(bottom = bottomBarSpace + ShellDefaults.LivePillMargin),
            )

            if (!hideBar) {
                MiuixFloatingNavBar(
                    destinations = ShellNavigation.topLevel,
                    selected = selected,
                    backdrop = backdrop,
                    onSelect = { destination ->
                        select(ShellNavigation.onTabSelected(route, destination))
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
                            ),
                        )
                        .padding(bottom = FloatingNavBarDefaults.BottomMargin),
                )
            }
        }
    } else {
        NavigationSuiteScaffold(
            navigationItems = {
                ShellNavigation.topLevel.forEach { destination ->
                    val current = destination == selected
                    NavigationSuiteItem(
                        selected = current,
                        onClick = { select(ShellNavigation.onTabSelected(route, destination)) },
                        icon = { Icon(destination.icon(current), contentDescription = null) },
                        label = {
                            Text(
                                text = stringResource(destination.titleRes),
                                maxLines = 1,
                            )
                        },
                    )
                }
            },
            modifier = modifier,
            navigationSuiteType = navigationSuiteType,
            navigationSuiteColors = if (pureBlack) {
                NavigationSuiteDefaults.colors(
                    shortNavigationBarContainerColor = MaterialTheme.colorScheme.background,
                    navigationBarContainerColor = MaterialTheme.colorScheme.background,
                )
            } else {
                NavigationSuiteDefaults.colors()
            },
        ) {
            Box(Modifier.fillMaxSize()) {
                hostContent(Modifier.fillMaxSize())
                LivePill(
                    state = pill,
                    onPrimaryAction = viewModel::onPillPrimaryAction,
                    onStop = viewModel::onPillStop,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
                            ),
                        )
                        .padding(bottom = ShellDefaults.LivePillMargin),
                )
            }
        }
    }
}

/** One tab's screen, as a page of the shell's pager. */
@Composable
private fun Tab(
    destination: ClockulaDestination,
    navController: NavHostController,
    dismissCandidates: LongArray,
    onDismissCandidatesConsumed: () -> Unit,
    onSettingsSectionOpenChanged: (Boolean) -> Unit,
) {
    when (destination) {
        ClockulaDestination.ALARMS -> AlarmsScreen(
            onEditAlarm = { navController.navigate(AlarmRoutes.editor(it)) },
            onCreateAlarm = { navController.navigate(AlarmRoutes.newEditor(it)) },
            onOpenGlobalRules = { navController.navigate(SettingsRoutes.GLOBAL_ALARM_RULES) },
            dismissCandidates = dismissCandidates,
            onDismissCandidatesConsumed = onDismissCandidatesConsumed,
        )
        ClockulaDestination.TIMERS -> TimersScreen(
            onEditTimer = { navController.navigate(TimerRoutes.editor(it)) },
            onAddTimer = { navController.navigate(TimerRoutes.NEW) },
        )
        ClockulaDestination.STOPWATCH -> StopwatchScreen()
        ClockulaDestination.WORLD_CLOCK -> WorldClockScreen()
        ClockulaDestination.SETTINGS -> SettingsScreen(
            onOpenSelfCheck = { navController.navigate(SettingsRoutes.SELF_CHECK) },
            onOpenBackup = { navController.navigate(SettingsRoutes.BACKUP) },
            onOpenBedtime = { navController.navigate(SettingsRoutes.BEDTIME) },
            onOpenHolidays = { navController.navigate(SettingsRoutes.HOLIDAYS) },
            onOpenGlobalRules = { navController.navigate(SettingsRoutes.GLOBAL_ALARM_RULES) },
            onOpenChangelog = { navController.navigate(SettingsRoutes.CHANGELOG) },
            onOpenLicense = { navController.navigate(SettingsRoutes.LICENSE) },
            onOpenPrivacy = { navController.navigate(SettingsRoutes.PRIVACY) },
            onSectionOpenChanged = onSettingsSectionOpenChanged,
        )
    }
}

private suspend fun PagerState.slideTo(page: Int) {
    val distance = page - currentPage
    if (abs(distance) > 1) scrollToPage(page - distance.sign)
    animateScrollToPage(page)
}
