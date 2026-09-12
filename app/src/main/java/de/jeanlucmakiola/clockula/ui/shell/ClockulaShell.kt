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
import de.jeanlucmakiola.clockula.ui.stopwatch.StopwatchScreen
import de.jeanlucmakiola.clockula.ui.timers.TimerEditorScreen
import de.jeanlucmakiola.clockula.ui.timers.TimerRoutes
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
    openTab: ClockulaDestination? = null,
    onTabOpened: () -> Unit = {},
    viewModel: ShellViewModel = hiltViewModel(),
    navController: NavHostController = rememberNavController(),
) {
    val pill by viewModel.livePill.collectAsStateWithLifecycle()
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val selected = ShellNavigation.destinationOf(route) ?: ShellNavigation.start
    val back = ShellNavigation.onBack(route)

    // Peer destinations have no spatial relationship, so tabs fade through
    // rather than sliding: a slide would claim a hierarchy that is not there.
    val fade = fadeThrough()

    // A notification's deep link, replayed as exactly the command a tab tap
    // produces — which is what the user expects, and it leaves M4's asserted
    // back policy alone: the start destination is still Alarms (M6 D24).
    LaunchedEffect(openTab) {
        val target = openTab ?: return@LaunchedEffect
        navController.replay(ShellNavigation.onTabSelected(route, target))
        onTabOpened()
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
                        AlarmsScreen(onEditAlarm = { navController.navigate(AlarmRoutes.editor(it)) })
                    }
                    // A sibling route in the same flat host, not a nested one:
                    // it is no tab, so the Alarms tab stays selected and the
                    // shell stands aside on back (M5 D1).
                    composable(
                        route = AlarmRoutes.EDITOR_PATTERN,
                        arguments = listOf(
                            navArgument(AlarmRoutes.ARG_ALARM_ID) { type = NavType.LongType },
                        ),
                    ) {
                        AlarmEditorScreen(onBack = { navController.popBackStack() })
                    }
                    composable(ClockulaDestination.TIMERS.route) {
                        TimersScreen(onEditTimer = { navController.navigate(TimerRoutes.editor(it)) })
                    }
                    // A sibling route in the same flat host, exactly as the
                    // alarm editor is: it is no tab, so the Timers tab stays
                    // selected and the shell stands aside on back (M5 D1).
                    composable(
                        route = TimerRoutes.EDITOR_PATTERN,
                        arguments = listOf(
                            navArgument(TimerRoutes.ARG_TIMER_ID) { type = NavType.LongType },
                        ),
                    ) {
                        TimerEditorScreen(onBack = { navController.popBackStack() })
                    }
                    composable(ClockulaDestination.STOPWATCH.route) { StopwatchScreen() }
                    composable(ClockulaDestination.WORLD_CLOCK.route) { WorldClockScreen() }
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
