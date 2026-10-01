package de.jeanlucmakiola.clockula.ui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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

/**
 * The adaptive navigation shell: four tabs, the live pill, predictive back.
 *
 * The navigation component itself is the M3 Expressive one chosen by window
 * size — a short navigation bar on a phone, a wide rail on a tablet — because
 * `NavigationSuiteScaffold`'s default already answers the tabletop posture and
 * the compact-*height* case that an `if (compact) bar else rail` would miss.
 *
 * The `NavHost` is the single source of truth for the selected tab: Navigation
 * Compose already saves its back stack through a `SavedStateHandle`, so the
 * selection survives rotation and process death with no mirror of our own.
 */
@Composable
fun ClockulaShell(
    modifier: Modifier = Modifier,
    openRequest: ShellRequest? = null,
    onRequestConsumed: () -> Unit = {},
    viewModel: ShellViewModel = hiltViewModel(),
    navController: NavHostController = rememberNavController(),
) {
    val pill by viewModel.livePill.collectAsStateWithLifecycle()
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val selected = ShellNavigation.selectedDestinationOf(route) ?: ShellNavigation.start
    val back = ShellNavigation.onBack(route)

    // Peer destinations have no spatial relationship, so tabs fade through
    // rather than sliding: a slide would claim a hierarchy that is not there.
    val fade = fadeThrough()

    // The `AlarmClock` contract's chooser, held across a rotation but not a
    // process death: the intent that asked has been consumed, and re-asking
    // would be a dialog with no provenance (M9 D13).
    var dismissCandidates by rememberSaveable { mutableStateOf(LongArray(0)) }

    // A notification's deep link — or the exported door's outcome — replayed as
    // exactly the command a tab tap produces, which is what the user expects,
    // and it leaves M4's asserted back policy alone: the start destination is
    // still Alarms (M6 D24, M9 D23).
    LaunchedEffect(openRequest) {
        when (val request = openRequest) {
            null -> return@LaunchedEffect
            is ShellRequest.OpenTab ->
                navController.replay(ShellNavigation.onTabSelected(route, request.destination))
            is ShellRequest.OpenAlarmEditor -> {
                // The same two steps the FAB takes, so the back stack is the one
                // M5 asserted: the tab, then the editor on top of it.
                navController.replay(
                    ShellNavigation.onTabSelected(route, ClockulaDestination.ALARMS),
                )
                navController.navigate(AlarmRoutes.editor(request.alarmId))
            }
            ShellRequest.ComposeTimer -> {
                // The same two steps the FAB takes: the tab, then the
                // full-screen setup page on top of it (M9 D7).
                navController.replay(
                    ShellNavigation.onTabSelected(route, ClockulaDestination.TIMERS),
                )
                navController.navigate(TimerRoutes.NEW)
            }
            is ShellRequest.ChooseAlarmToDismiss -> {
                navController.replay(
                    ShellNavigation.onTabSelected(route, ClockulaDestination.ALARMS),
                )
                dismissCandidates = request.alarmIds.toLongArray()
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
                    onClick = {
                        navController.replay(ShellNavigation.onTabSelected(route, destination))
                    },
                    // The label is right there beside it; announcing the glyph
                    // too would only say everything twice.
                    icon = { Icon(destination.icon(current), contentDescription = null) },
                    label = { Text(stringResource(destination.titleRes)) },
                )
            }
        },
        modifier = modifier.predictiveBack(
            onBack = {
                if (back is ShellBackAction.GoTo) {
                    navController.replay(ShellNavigation.onTabSelected(route, back.destination))
                }
            },
            // On Alarms the handler stands aside, so the gesture previews
            // *leaving the app* — which is what it is about to do.
            enabled = back is ShellBackAction.GoTo,
        ),
    ) {
        Box(Modifier.fillMaxSize()) {
            CompositionLocalProvider(
                LocalLivePillInset provides if (pill != null) ShellDefaults.LivePillBand else 0.dp,
            ) {
                NavHost(
                    navController = navController,
                    startDestination = ShellNavigation.start.route,
                    enterTransition = { fade.targetContentEnter },
                    exitTransition = { fade.initialContentExit },
                    popEnterTransition = { fade.targetContentEnter },
                    popExitTransition = { fade.initialContentExit },
                ) {
                    composable(ClockulaDestination.ALARMS.route) {
                        AlarmsScreen(
                            onEditAlarm = { navController.navigate(AlarmRoutes.editor(it)) },
                            onCreateAlarm = { navController.navigate(AlarmRoutes.newEditor(it)) },
                            onOpenSettings = { navController.navigate(SettingsRoutes.MAIN) },
                            dismissCandidates = dismissCandidates,
                            onDismissCandidatesConsumed = { dismissCandidates = LongArray(0) },
                        )
                    }
                    // A sibling route in the same flat host, not a nested one:
                    // it is no tab, so the Alarms tab stays selected and the
                    // shell stands aside on back (M5 D1).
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
                    composable(ClockulaDestination.TIMERS.route) {
                        TimersScreen(
                            onEditTimer = { navController.navigate(TimerRoutes.editor(it)) },
                            onAddTimer = { navController.navigate(TimerRoutes.NEW) },
                            onOpenSettings = { navController.navigate(SettingsRoutes.MAIN) },
                        )
                    }
                    // Sibling routes in the same flat host, exactly as the
                    // alarm editor is: neither is a tab, so the Timers tab
                    // stays selected and the shell stands aside on back (M5 D1).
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
                    composable(ClockulaDestination.STOPWATCH.route) {
                        StopwatchScreen(
                            onOpenSettings = { navController.navigate(SettingsRoutes.MAIN) },
                        )
                    }
                    composable(ClockulaDestination.WORLD_CLOCK.route) {
                        WorldClockScreen(
                            onOpenSettings = { navController.navigate(SettingsRoutes.MAIN) },
                        )
                    }
                    // Sibling routes, reachable from any tab via the gear — no
                    // single tab owns Settings, which is why ShellNavigation
                    // deliberately maps none of these to a parent destination.
                    composable(SettingsRoutes.MAIN) {
                        SettingsScreen(
                            onBack = { navController.popBackStack() },
                            onOpenSelfCheck = { navController.navigate(SettingsRoutes.SELF_CHECK) },
                            onOpenBackup = { navController.navigate(SettingsRoutes.BACKUP) },
                        )
                    }
                    composable(SettingsRoutes.SELF_CHECK) {
                        SelfCheckScreen(onBack = { navController.popBackStack() })
                    }
                    composable(SettingsRoutes.BACKUP) {
                        BackupScreen(onBack = { navController.popBackStack() })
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

/** Replays a [TabNavCommand] — the policy's decision — onto the controller. */
private fun NavHostController.replay(command: TabNavCommand) {
    navigate(command.route) {
        popUpTo(command.popUpTo) {
            inclusive = command.popUpToInclusive
            saveState = command.saveState
        }
        launchSingleTop = command.launchSingleTop
        restoreState = command.restoreState
    }
}
