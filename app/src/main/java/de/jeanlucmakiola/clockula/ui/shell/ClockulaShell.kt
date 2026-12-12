package de.jeanlucmakiola.clockula.ui.shell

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
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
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
import androidx.navigation.navArgument
import androidx.navigation.compose.rememberNavController
import de.jeanlucmakiola.clockula.ui.alarms.AlarmEditorScreen
import de.jeanlucmakiola.clockula.ui.alarms.AlarmRoutes
import de.jeanlucmakiola.clockula.ui.alarms.AlarmsScreen
import de.jeanlucmakiola.clockula.ui.bedtime.BedtimeScreen
import de.jeanlucmakiola.clockula.ui.settings.BackupScreen
import de.jeanlucmakiola.clockula.ui.settings.SelfCheckScreen
import de.jeanlucmakiola.clockula.ui.settings.SettingsRoutes
import de.jeanlucmakiola.clockula.ui.settings.SettingsScreen
import de.jeanlucmakiola.clockula.ui.stopwatch.StopwatchScreen
import de.jeanlucmakiola.clockula.ui.timers.TimerEditorScreen
import de.jeanlucmakiola.clockula.ui.timers.TimerRoutes
import de.jeanlucmakiola.clockula.ui.timers.TimerSetupScreen
import de.jeanlucmakiola.clockula.ui.timers.TimersScreen
import de.jeanlucmakiola.clockula.ui.worldclock.WorldClockScreen
import de.jeanlucmakiola.floret.identity.fadeThrough
import de.jeanlucmakiola.floret.identity.predictiveBack
import de.jeanlucmakiola.floret.identity.rememberReduceMotion
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * The adaptive navigation shell: four tabs, the live pill, predictive back.
 *
 * The navigation component itself is the M3 Expressive one chosen by window
 * size — a short navigation bar on a phone, a wide rail on a tablet — because
 * `NavigationSuiteScaffold`'s default already answers the tabletop posture and
 * the compact-*height* case that an `if (compact) bar else rail` would miss.
 * The shell computes that default itself, with the scaffold's own function, so
 * the pager can ask the same answer whether it may swipe.
 *
 * The four tabs are the pages of one [HorizontalPager] on a single `NavHost`
 * route, [ShellNavigation.TABS_ROUTE], so they can be swiped between under a
 * navigation bar ([ShellNavigation.swipesBetweenTabs] says why not under a
 * rail). The pager is the single source of truth for the selected tab — its
 * state is saveable, so the tab survives rotation and process death with no
 * mirror of ours to drift — and the `NavHost` holds only what is pushed over
 * the tabs: the editors, the timer setup page, Settings.
 *
 * With [pureBlack] the bar sits on the black ground rather than on
 * `surfaceContainer`, so the bottom of the screen is black down to the
 * system navigation bar (#28).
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

    // Hoisted above the NavHost, so it outlives the tabs route while a nested
    // screen covers it, and a tab tap from an editor can still move it.
    val pagerState = rememberPagerState(initialPage = ShellNavigation.pageOf(ShellNavigation.start)) {
        ShellNavigation.topLevel.size
    }
    // A tapped tab is selected from the tap on, not from whichever page the
    // slide happens to pass through on its way there.
    var tabInFlight by remember { mutableStateOf<ClockulaDestination?>(null) }
    val selected = tabInFlight ?: ShellNavigation.destinationAt(pagerState.targetPage)
    val back = ShellNavigation.onBack(route, selected)

    val navigationSuiteType = NavigationSuiteScaffoldDefaults.navigationSuiteType(currentWindowAdaptiveInfo())

    // A nested screen is no peer of the tabs and has no spatial relationship
    // to them, so it fades through rather than sliding.
    val fade = fadeThrough()

    // The `AlarmClock` contract's chooser, held across a rotation but not a
    // process death: the intent that asked has been consumed, and re-asking
    // would be a dialog with no provenance (M9 D13).
    var dismissCandidates by rememberSaveable { mutableStateOf(LongArray(0)) }

    // Replays a TabSelection — the policy's decision — onto the controller
    // and the pager.
    fun select(selection: TabSelection) {
        if (selection.popToTabs) navController.popBackStack(ShellNavigation.TABS_ROUTE, inclusive = false)
        val page = ShellNavigation.pageOf(selection.destination)
        if (!selection.animate || reduceMotion) {
            // Safe while the pager is not composed: the request is read on its
            // next measure, which is when the tabs route comes back.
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

    // A notification's or widget's deep link — or the exported door's
    // outcome — lands on its tab whatever was open there: a nested screen is
    // popped rather than resumed. The start tab is still Alarms, so M4's
    // asserted back policy is left alone (M6 D24, M9 D23).
    LaunchedEffect(openRequest) {
        when (val request = openRequest) {
            null -> return@LaunchedEffect
            is ShellRequest.OpenTab -> select(ShellNavigation.onTabRequested(route, request.destination))
            is ShellRequest.OpenAlarmEditor -> {
                // The same two steps the FAB takes, so the back stack is the one
                // M5 asserted: the tab, then the editor on top of it.
                select(ShellNavigation.onTabRequested(route, ClockulaDestination.ALARMS))
                navController.navigate(AlarmRoutes.editor(request.alarmId))
            }
            ShellRequest.ComposeTimer -> {
                // The same two steps the FAB takes: the tab, then the
                // full-screen setup page on top of it (M9 D7).
                select(ShellNavigation.onTabRequested(route, ClockulaDestination.TIMERS))
                navController.navigate(TimerRoutes.NEW)
            }
            is ShellRequest.ChooseAlarmToDismiss -> {
                select(ShellNavigation.onTabRequested(route, ClockulaDestination.ALARMS))
                dismissCandidates = request.alarmIds.toLongArray()
            }
            ShellRequest.OpenBedtime -> {
                // Over whichever tab is showing, after popping anything nested,
                // so back from it returns to the tabs.
                select(ShellNavigation.onTabRequested(route, selected))
                navController.navigate(SettingsRoutes.BEDTIME)
            }
        }
        onRequestConsumed()
    }

    NavigationSuiteScaffold(
        navigationItems = {
            ShellNavigation.topLevel.forEach { destination ->
                val current = destination == selected
                NavigationSuiteItem(
                    selected = current,
                    onClick = { select(ShellNavigation.onTabSelected(route, destination)) },
                    // The label is right there beside it; announcing the glyph
                    // too would only say everything twice.
                    icon = { Icon(destination.icon(current), contentDescription = null) },
                    label = { Text(stringResource(destination.titleRes)) },
                )
            }
        },
        modifier = modifier.predictiveBack(
            onBack = {
                if (back is ShellBackAction.GoTo) select(ShellNavigation.onTabSelected(route, back.destination))
            },
            // On Alarms the handler stands aside, so the gesture previews
            // *leaving the app* — which is what it is about to do.
            enabled = back is ShellBackAction.GoTo,
        ),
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
            CompositionLocalProvider(
                LocalLivePillInset provides if (pill != null) ShellDefaults.LivePillBand else 0.dp,
            ) {
                NavHost(
                    navController = navController,
                    startDestination = ShellNavigation.TABS_ROUTE,
                    enterTransition = { fade.targetContentEnter },
                    exitTransition = { fade.initialContentExit },
                    popEnterTransition = { fade.targetContentEnter },
                    popExitTransition = { fade.initialContentExit },
                ) {
                    composable(ShellNavigation.TABS_ROUTE) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                            // beyondViewportPageCount stays 0: a tab is composed
                            // only while it is on screen, so the stopwatch's
                            // ~60 Hz readout costs nothing from next door. An
                            // off-screen tab keeps its saveable state (scroll
                            // position and the like) under its key, and its
                            // ViewModel in this route's store.
                            key = { ShellNavigation.destinationAt(it).key },
                            userScrollEnabled = ShellNavigation.swipesBetweenTabs(navigationSuiteType),
                        ) { page ->
                            Tab(
                                destination = ShellNavigation.destinationAt(page),
                                navController = navController,
                                dismissCandidates = dismissCandidates,
                                onDismissCandidatesConsumed = { dismissCandidates = LongArray(0) },
                            )
                        }
                    }
                    // Nested screens in the same flat host: none is a tab, so
                    // the pager keeps the tab underneath selected and the shell
                    // stands aside on back (M5 D1).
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
                        AlarmEditorScreen(
                            onBack = { navController.popBackStack() },
                            openTimePicker = entry.arguments?.getBoolean(AlarmRoutes.ARG_PICK_TIME) == true,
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
                    // Reachable from any tab via the gear — no single tab owns
                    // Settings, and the tab it was opened from stays selected.
                    composable(SettingsRoutes.MAIN) {
                        SettingsScreen(
                            onBack = { navController.popBackStack() },
                            onOpenSelfCheck = { navController.navigate(SettingsRoutes.SELF_CHECK) },
                            onOpenBackup = { navController.navigate(SettingsRoutes.BACKUP) },
                            onOpenBedtime = { navController.navigate(SettingsRoutes.BEDTIME) },
                        )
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
                }
            }
            // In the pill's own band above the navigation component, not in the
            // scaffold's primary-action slot: a collapsed wide rail is ~96dp
            // across and cannot hold `1:23:45 ⏸ ⏹`. `windowInsetsPadding`
            // honours what the nav suite already consumed, so this adds nothing
            // in compact and clears the gesture bar on the rail layout.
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

/** One tab's screen, as a page of the shell's pager. */
@Composable
private fun Tab(
    destination: ClockulaDestination,
    navController: NavHostController,
    dismissCandidates: LongArray,
    onDismissCandidatesConsumed: () -> Unit,
) {
    val openSettings = { navController.navigate(SettingsRoutes.MAIN) }
    when (destination) {
        ClockulaDestination.ALARMS -> AlarmsScreen(
            onEditAlarm = { navController.navigate(AlarmRoutes.editor(it)) },
            onCreateAlarm = { navController.navigate(AlarmRoutes.newEditor(it)) },
            onOpenSettings = openSettings,
            dismissCandidates = dismissCandidates,
            onDismissCandidatesConsumed = onDismissCandidatesConsumed,
        )
        ClockulaDestination.TIMERS -> TimersScreen(
            onEditTimer = { navController.navigate(TimerRoutes.editor(it)) },
            onAddTimer = { navController.navigate(TimerRoutes.NEW) },
            onOpenSettings = openSettings,
        )
        ClockulaDestination.STOPWATCH -> StopwatchScreen(onOpenSettings = openSettings)
        ClockulaDestination.WORLD_CLOCK -> WorldClockScreen(onOpenSettings = openSettings)
    }
}

/**
 * Slides to [page] from its neighbour: a tap two or three tabs away would
 * otherwise compose — and flash past — every tab in between.
 */
private suspend fun PagerState.slideTo(page: Int) {
    val distance = page - currentPage
    if (abs(distance) > 1) scrollToPage(page - distance.sign)
    animateScrollToPage(page)
}
