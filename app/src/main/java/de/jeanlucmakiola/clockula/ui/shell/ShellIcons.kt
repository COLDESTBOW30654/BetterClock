package de.jeanlucmakiola.clockula.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import de.jeanlucmakiola.clockula.ui.common.AppIcons

/** 底部导航图标：Miuix 下使用 `MiuixIcons` 粗细字重切换（`Demibold` / `Regular`），MD3 下保留填充/描边图标。 */
@Composable
internal fun ClockulaDestination.icon(selected: Boolean): ImageVector = when (this) {
    ClockulaDestination.ALARMS -> AppIcons.alarm(selected)
    ClockulaDestination.TIMERS -> AppIcons.timer(selected)
    ClockulaDestination.STOPWATCH -> AppIcons.stopwatch(selected)
    ClockulaDestination.WORLD_CLOCK -> AppIcons.worldClock(selected)
    ClockulaDestination.SETTINGS -> AppIcons.settings(selected)
}
